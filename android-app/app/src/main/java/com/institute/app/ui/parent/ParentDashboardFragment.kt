package com.institute.app.ui.parent

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.google.android.gms.maps.*
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.PolygonOptions
import com.institute.app.R

class ParentDashboardFragment : Fragment(), OnMapReadyCallback {

    private lateinit var googleMap: GoogleMap

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_parent_dashboard, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val mapFragment = childFragmentManager.findFragmentById(R.id.map_fragment) as SupportMapFragment
        mapFragment.getMapAsync(this)
    }

    override fun onMapReady(map: GoogleMap) {
        googleMap = map
        googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(15.35, 75.13), 15f))

        // Draw geofence
        val geofence = PolygonOptions()
            .add(LatLng(15.3500, 75.1350))
            .add(LatLng(15.3500, 75.1400))
            .add(LatLng(15.3550, 75.1400))
            .add(LatLng(15.3550, 75.1350))
            .strokeColor(0xFF0000FF.toInt())
            .fillColor(0x220000FF)
        googleMap.addPolygon(geofence)

        // Mock student locations
        val students = listOf(
            Pair("STU001", LatLng(15.352, 75.137)),
            Pair("STU002", LatLng(15.353, 75.138)),
            Pair("STU003", LatLng(15.351, 75.136))
        )
        students.forEach { (id, location) ->
            googleMap.addMarker(MarkerOptions().position(location).title("Student $id"))
        }
    }
}