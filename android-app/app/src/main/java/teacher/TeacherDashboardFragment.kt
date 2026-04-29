package com.institute.app.ui.teacher

import android.graphics.Color
import android.os.Bundle
import android.view.*
import android.widget.TextView
import androidx.cardview.widget.CardView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.gms.maps.*
import com.google.android.gms.maps.model.*
import com.institute.app.R
import com.institute.app.SessionManager

class TeacherDashboardFragment : Fragment(), OnMapReadyCallback {

    private lateinit var googleMap: GoogleMap
    private lateinit var sessionManager: SessionManager

    private val mockStudents = listOf(
        mapOf("id" to "STU001", "name" to "Ravi K.",   "inside" to true,  "lat" to 15.3520, "lng" to 75.1370),
        mapOf("id" to "STU002", "name" to "Priya M.",  "inside" to true,  "lat" to 15.3530, "lng" to 75.1380),
        mapOf("id" to "STU003", "name" to "Arun S.",   "inside" to false, "lat" to 15.3560, "lng" to 75.1420),
        mapOf("id" to "STU004", "name" to "Neha P.",   "inside" to true,  "lat" to 15.3515, "lng" to 75.1365),
        mapOf("id" to "STU005", "name" to "Vikram D.", "inside" to true,  "lat" to 15.3525, "lng" to 75.1375),
    )

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_teacher_dashboard, container, false)
        sessionManager = SessionManager(requireContext())

        val insideCount  = mockStudents.count { it["inside"] == true }
        val outsideCount = mockStudents.count { it["inside"] == false }
        view.findViewById<TextView>(R.id.tv_inside_count).text  = "$insideCount"
        view.findViewById<TextView>(R.id.tv_outside_count).text = "$outsideCount"
        view.findViewById<TextView>(R.id.tv_total_count).text   = "${mockStudents.size}"

        val mapFragment = childFragmentManager
            .findFragmentById(R.id.teacher_map_fragment) as SupportMapFragment
        mapFragment.getMapAsync(this)

        val recycler = view.findViewById<RecyclerView>(R.id.student_list)
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = StudentListAdapter(mockStudents)

        return view
    }

    override fun onMapReady(map: GoogleMap) {
        googleMap = map
        googleMap.addPolygon(
            PolygonOptions()
                .add(
                    LatLng(15.3500, 75.1350), LatLng(15.3500, 75.1400),
                    LatLng(15.3550, 75.1400), LatLng(15.3550, 75.1350)
                )
                .strokeColor(Color.parseColor("#F5A623"))
                .fillColor(Color.argb(40, 245, 166, 35))
                .strokeWidth(3f)
        )
        mockStudents.forEach { student ->
            val inside = student["inside"] as Boolean
            googleMap.addMarker(
                MarkerOptions()
                    .position(LatLng(student["lat"] as Double, student["lng"] as Double))
                    .title(student["name"] as String)
                    .snippet(if (inside) "Inside campus" else "Outside campus")
                    .icon(BitmapDescriptorFactory.defaultMarker(
                        if (inside) BitmapDescriptorFactory.HUE_GREEN
                        else BitmapDescriptorFactory.HUE_RED
                    ))
            )
        }
        googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(15.3525, 75.1375), 15f))
    }
}

class StudentListAdapter(private val students: List<Map<String, Any>>) :
    RecyclerView.Adapter<StudentListAdapter.VH>() {

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        val tvAvatar: TextView  = view.findViewById(R.id.tv_avatar)
        val tvName: TextView    = view.findViewById(R.id.tv_student_name)
        val tvId: TextView      = view.findViewById(R.id.tv_student_id)
        val tvStatus: TextView  = view.findViewById(R.id.tv_student_status)
        val statusCard: CardView = view.findViewById(R.id.status_card)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_student, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val student = students[position]
        val inside  = student["inside"] as Boolean
        val name    = student["name"] as String
        holder.tvAvatar.text = name.first().toString()
        holder.tvName.text   = name
        holder.tvId.text     = student["id"] as String
        holder.tvStatus.text = if (inside) "Inside" else "Outside"
        holder.statusCard.setCardBackgroundColor(
            Color.parseColor(if (inside) "#27AE60" else "#E74C3C")
        )
    }

    override fun getItemCount() = students.size
}