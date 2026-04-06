package com.example.deliverytracker.models

data class DeliveryPoint(
    val id: String,
    val title: String,
    val lat: Double,
    val lng: Double,
    val address: String,
    var status: String, // "pending", "in_progress", "completed"
    val customerName: String? = null,
    val customerPhone: String? = null,
    val deliveryTime: Long? = null,
    val notes: String? = null
)