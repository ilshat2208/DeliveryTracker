package com.example.deliverytracker.utils

import android.content.Context
import android.content.SharedPreferences
import com.example.deliverytracker.models.TrackPoint
import com.example.deliverytracker.models.TrackRecord
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class TrackManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("tracks", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun saveTrack(track: TrackRecord) {
        val tracks = getAllTracks().toMutableList()
        tracks.add(0, track) // Добавляем в начало
        val json = gson.toJson(tracks)
        prefs.edit().putString("all_tracks", json).apply()
    }

    fun getAllTracks(): List<TrackRecord> {
        val json = prefs.getString("all_tracks", "[]")
        val type = object : TypeToken<List<TrackRecord>>() {}.type
        return gson.fromJson(json, type)
    }

    fun deleteTrack(trackId: String) {
        val tracks = getAllTracks().filter { it.id != trackId }
        val json = gson.toJson(tracks)
        prefs.edit().putString("all_tracks", json).apply()
    }

    fun clearAllTracks() {
        prefs.edit().remove("all_tracks").apply()
    }
}