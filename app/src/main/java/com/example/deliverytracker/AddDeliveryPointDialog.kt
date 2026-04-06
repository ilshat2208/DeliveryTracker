package com.example.deliverytracker

import android.app.Dialog
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment
import com.example.deliverytracker.models.DeliveryPoint
import java.util.UUID

class AddDeliveryPointDialog : DialogFragment() {

    interface OnPointAddedListener {
        fun onPointAdded(point: DeliveryPoint)
    }

    private var listener: OnPointAddedListener? = null

    fun setOnPointAddedListener(listener: OnPointAddedListener) {
        this.listener = listener
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val builder = AlertDialog.Builder(requireActivity())
        val inflater = requireActivity().layoutInflater
        val view = inflater.inflate(R.layout.dialog_add_delivery_point, null)

        val etTitle = view.findViewById<EditText>(R.id.etTitle)
        val etAddress = view.findViewById<EditText>(R.id.etAddress)
        val etLat = view.findViewById<EditText>(R.id.etLat)
        val etLng = view.findViewById<EditText>(R.id.etLng)
        val btnAdd = view.findViewById<Button>(R.id.btnAddPoint)
        val btnCancel = view.findViewById<Button>(R.id.btnCancel)

        builder.setView(view)
        builder.setTitle("Добавить точку доставки")

        val dialog = builder.create()

        btnAdd.setOnClickListener {
            val title = etTitle.text.toString()
            val address = etAddress.text.toString()
            val latText = etLat.text.toString()
            val lngText = etLng.text.toString()

            if (title.isEmpty() || address.isEmpty() || latText.isEmpty() || lngText.isEmpty()) {
                Toast.makeText(requireContext(), "Заполните все поля", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            try {
                val lat = latText.toDouble()
                val lng = lngText.toDouble()

                val newPoint = DeliveryPoint(
                    id = UUID.randomUUID().toString(),
                    title = title,
                    lat = lat,
                    lng = lng,
                    address = address,
                    status = "pending"
                )

                listener?.onPointAdded(newPoint)
                dialog.dismiss()

            } catch (e: NumberFormatException) {
                Toast.makeText(requireContext(), "Неверный формат координат", Toast.LENGTH_SHORT).show()
            }
        }

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        return dialog
    }
}