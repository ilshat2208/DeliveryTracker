package com.example.deliverytracker.models

import com.google.gson.annotations.SerializedName

data class RouteResponse(
    @SerializedName("routes") val routes: List<Route>
)

data class Route(
    @SerializedName("geometry") val geometry: String,
    @SerializedName("distance") val distance: Double,
    @SerializedName("duration") val duration: Double
)