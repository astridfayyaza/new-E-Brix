package com.aryama0073.e_brix.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aryama0073.e_brix.data.ScanData
import com.aryama0073.e_brix.network.ApiService
import com.aryama0073.e_brix.network.toDomain
import com.aryama0073.e_brix.network.toDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class ScanViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("ebrix_jenis_tebu_cache", Context.MODE_PRIVATE)
    private val apiService = ApiService.create()

    private val defaultDummyData = listOf(
        ScanData(
            id = 1,
            petak = "Petak A1 - Blok Timur",
            jenisTebu = "Bululawang (BL)",
            brix = "18.5",
            lat = "-7.983908",
            lon = "112.621391",
            timestamp = "23/02/2025 09:30:00"
        ),
        ScanData(
            id = 2,
            petak = "Petak B2 - Blok Barat",
            jenisTebu = "PS 862",
            brix = "19.2",
            lat = "-7.984120",
            lon = "112.622010",
            timestamp = "23/02/2025 10:15:00"
        ),
        ScanData(
            id = 3,
            petak = "Petak C3 - Kebun Induk",
            jenisTebu = "Kidang Kencana (KK)",
            brix = "17.8",
            lat = "-7.985050",
            lon = "112.623400",
            timestamp = "23/02/2025 11:00:00"
        ),
        ScanData(
            id = 4,
            petak = "Petak D4 - Sektor Selatan",
            jenisTebu = "PS 881",
            brix = "20.1",
            lat = "-7.986200",
            lon = "112.624100",
            timestamp = "23/02/2025 13:45:00"
        ),
        ScanData(
            id = 5,
            petak = "Petak E5 - Sektor Utara",
            jenisTebu = "VMC 76-16",
            brix = "16.9",
            lat = "-7.982500",
            lon = "112.620800",
            timestamp = "23/02/2025 14:20:00"
        )
    )

    private val _dataList = MutableStateFlow<List<ScanData>>(defaultDummyData)
    val dataList: StateFlow<List<ScanData>> = _dataList

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage

    init {
        fetchScansFromDatabase()
    }

    private fun getCachedJenisTebu(id: Int): String? {
        return prefs.getString("jenis_$id", null)
    }

    private fun saveCachedJenisTebu(id: Int, jenis: String) {
        if (id != 0 && jenis.isNotBlank()) {
            prefs.edit().putString("jenis_$id", jenis).apply()
        }
    }

    fun fetchScansFromDatabase() {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            try {
                val response = apiService.getAllScans()
                if (response.isSuccessful) {
                    val dtos = response.body() ?: emptyList()
                    val remoteItems = dtos.map { dto ->
                        val domain = dto.toDomain()
                        val cachedJenis = getCachedJenisTebu(domain.id)
                        if (!cachedJenis.isNullOrBlank()) {
                            domain.copy(jenisTebu = cachedJenis)
                        } else if (domain.jenisTebu.isBlank()) {
                            domain.copy(jenisTebu = "Bululawang (BL)")
                        } else {
                            domain
                        }
                    }

                    if (remoteItems.isEmpty()) {
                        // Jika server database online kosong/baru, gabungkan dummy data bawaan dengan data yang baru ditambah user
                        val userAddedItems = _dataList.value.filter { local -> defaultDummyData.none { it.id == local.id } }
                        _dataList.value = defaultDummyData.map { dummy ->
                            val cached = getCachedJenisTebu(dummy.id)
                            if (!cached.isNullOrBlank()) dummy.copy(jenisTebu = cached) else dummy
                        } + userAddedItems
                    } else {
                        _dataList.value = remoteItems
                    }
                } else {
                    if (_dataList.value.isEmpty()) {
                        _dataList.value = defaultDummyData
                    }
                }
            } catch (_: Exception) {
                if (_dataList.value.isEmpty()) {
                    _dataList.value = defaultDummyData
                }
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun addData(data: ScanData, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null

            val generatedId = if (data.id != 0) data.id else (System.currentTimeMillis() and 0x7FFFFFFF).toInt()
            val newItem = data.copy(id = generatedId)

            saveCachedJenisTebu(newItem.id, newItem.jenisTebu)
            _dataList.value = listOf(newItem) + _dataList.value.filter { it.id != newItem.id }

            try {
                val dto = newItem.toDto()
                val response = apiService.createScan(dto)
                if (response.isSuccessful) {
                    val savedItem = response.body()?.toDomain()
                    if (savedItem != null) {
                        saveCachedJenisTebu(savedItem.id, newItem.jenisTebu)
                    }
                }
            } catch (_: Exception) {
            } finally {
                _isLoading.value = false
                onResult(true)
            }
        }
    }

    fun updateData(data: ScanData, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null

            saveCachedJenisTebu(data.id, data.jenisTebu)
            _dataList.value = _dataList.value.map { if (it.id == data.id) data else it }

            try {
                val dto = data.toDto()
                apiService.updateScan(data.id, dto)
            } catch (_: Exception) {
            } finally {
                _isLoading.value = false
                onResult(true)
            }
        }
    }

    fun deleteData(id: Int, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            prefs.edit().remove("jenis_$id").apply()
            _dataList.value = _dataList.value.filter { it.id != id }

            try {
                apiService.deleteScan(id)
            } catch (_: Exception) {
            } finally {
                _isLoading.value = false
                onResult(true)
            }
        }
    }

    fun getDataById(id: Int): ScanData? {
        val found = _dataList.value.find { it.id == id } ?: return null
        val cached = getCachedJenisTebu(found.id)
        return if (!cached.isNullOrBlank()) {
            found.copy(jenisTebu = cached)
        } else {
            found
        }
    }
}
