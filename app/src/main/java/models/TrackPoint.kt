package com.example.deliverytracker.models

data class TrackPoint(
    val lat: Double,
    val lng: Double,
    val timestamp: Long,
    val accuracy: Float
)