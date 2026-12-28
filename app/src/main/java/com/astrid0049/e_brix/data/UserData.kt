package com.astrid0049.e_brix.data

data class UserData(
    val email: String,
    val displayName: String?,
    val photoUrl: String?,
    val isPetugas: Boolean = false,
    val roleLabel: String = "Petani Mitra",
)
