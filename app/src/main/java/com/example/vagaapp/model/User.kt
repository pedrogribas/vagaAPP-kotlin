// Arquivo: User.kt
// Localização: app/src/main/java/com/example/vagaapp/model/User.kt
// Ação: Crie este novo arquivo na sua pasta 'model'.

package com.example.vagaapp.model

data class User(
    val uid: String = "",
    val email: String? = "",
    val role: String = "" // "driver" ou "owner"
)
