package com.institute.app.ui.admin

import android.graphics.Color
import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.fragment.app.Fragment
import com.google.android.gms.maps.*
import com.google.android.gms.maps.model.*
import com.institute.app.R
import com.institute.app.SessionManager
import com.institute.app.data.network.ApiClient
import com.institute.app.data.network.MessageRequest
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class AdminDashboardFragment : Fragment(), OnMapReadyCallback {

    private lateinit var googleMap: GoogleMap
    private lateinit var sessionManager: SessionManager

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_admin_dashboard, container, false)
        sessionManager = SessionManager(requireContext())

        // Setup map
        val mapFragment = childFragmentManager
            .findFragmentById(R.id.admin_map_fragment) as SupportMapFragment
        mapFragment.getMapAsync(this)

        // Stats
        view.findViewById<TextView>(R.id.tv_total_students).text = "24"
        view.findViewById<TextView>(R.id.tv_online_gadgets).text = "21"
        view.findViewById<TextView>(R.id.tv_alerts_today).text = "2"

        // Message broadcast
        val etMessage = view.findViewById<EditText>(R.id.et_broadcast_message)
        val btnSend   = view.findViewById<Button>(R.id.btn_send_message)

        btnSend.setOnClickListener {
            val text = etMessage.text.toString().trim()
            if (text.isEmpty()) {
                Toast.makeText(requireContext(), "Enter a message", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            sendBroadcastMessage(text, etMessage, btnSend)
        }

        return view
    }

    override fun onMapReady(map: GoogleMap) {
        googleMap = map

        // Draw campus geofence
        val polygonOptions = PolygonOptions()
            .add(
                LatLng(15.3500, 75.1350),
                LatLng(15.3500, 75.1400),
                LatLng(15.3550, 75.1400),
                LatLng(15.3550, 75.1350),
            )
            .strokeColor(Color.parseColor("#1D9E75"))
            .fillColor(Color.argb(40, 29, 158, 117))
            .strokeWidth(4f)
        googleMap.addPolygon(polygonOptions)

        // Show all student markers
        val students = listOf(
            Triple("Ravi K.",   LatLng(15.3520, 75.1370), true),
            Triple("Priya M.",  LatLng(15.3530, 75.1380), true),
            Triple("Arun S.",   LatLng(15.3560, 75.1420), false),
            Triple("Neha P.",   LatLng(15.3515, 75.1365), true),
            Triple("Vikram D.", LatLng(15.3525, 75.1375), true),
        )

        students.forEach { (name, pos, inside) ->
            googleMap.addMarker(
                MarkerOptions()
                    .position(pos)
                    .title(name)
                    .snippet(if (inside) "Inside" else "OUTSIDE")
                    .icon(BitmapDescriptorFactory.defaultMarker(
                        if (inside) BitmapDescriptorFactory.HUE_GREEN
                        else BitmapDescriptorFactory.HUE_RED
                    ))
            )
        }

        googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(15.3525, 75.1375), 15f))

        // Allow admin to tap map and add geofence points
        googleMap.setOnMapClickListener { latLng ->
            Toast.makeText(
                requireContext(),
                "Tapped: ${latLng.latitude}, ${latLng.longitude}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun sendBroadcastMessage(
        text: String,
        etMessage: EditText,
        btnSend: Button
    ) {
        btnSend.isEnabled = false
        btnSend.text = "Sending..."

        lifecycleScope.launch {
            try {
                val token = "Bearer ${sessionManager.authToken}"
                ApiClient.instance.broadcastMessage(
                    token,
                    MessageRequest(text, null)
                )
                Toast.makeText(
                    requireContext(),
                    "Message sent to all gadgets!",
                    Toast.LENGTH_LONG
                ).show()
                etMessage.text.clear()
            } catch (e: Exception) {
                Toast.makeText(
                    requireContext(),
                    "Failed to send message",
                    Toast.LENGTH_SHORT
                ).show()
            } finally {
                btnSend.isEnabled = true
                btnSend.text = "Send to All Gadgets"
            }
        }
    }
}