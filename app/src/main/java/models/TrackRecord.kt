package com.example.deliverytracker.models

import java.util.Date
import java.util.UUID

data class TrackRecord(
    val id: String = UUID.randomUUID().toString(),
    val date: Date = Date(),
    val duration: Long = 0, // в секундах
    val distance: Double = 0.0, // в километрах
    val avgSpeed: Double = 0.0, // в км/ч
    val points: List<TrackPoint> = emptyList()
)
