// Arquivo: ParkingSpot.kt
// Localização: app/src/main/java/com/example/vagaapp/model/ParkingSpot.kt

package com.example.vagaapp.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.GeoPoint

data class ParkingSpot(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val address: String = "",
    val description: String = "",
    val pricePerHour: Double = 0.0,
    val location: GeoPoint? = null,
    val available: Boolean = true,
    val rented: Boolean = false,
    val rentedByDriverId: String? = null,
    val rentedByDriverEmail: String? = null,
    val rentedAt: Timestamp? = null
)
