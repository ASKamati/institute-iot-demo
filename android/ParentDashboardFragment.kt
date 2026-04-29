// ─────────────────────────────────────────────────────────────
//  ParentDashboardFragment.kt
//  Android — Parent role screen
//  Features: live map tracking, breach / SOS / attendance alerts
//  Dependencies: Google Maps SDK, Socket.IO Android, Retrofit,
//                Firebase Messaging, Coroutines
// ─────────────────────────────────────────────────────────────

package com.institute.app.ui.parent

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.*
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.*
import androidx.recyclerview.widget.*
import com.google.android.gms.maps.*
import com.google.android.gms.maps.model.*
import com.institute.app.R
import com.institute.app.data.model.*
import com.institute.app.data.network.*
import com.institute.app.databinding.FragmentParentDashboardBinding
import dagger.hilt.android.AndroidEntryPoint
import io.socket.client.IO
import io.socket.client.Socket
import kotlinx.coroutines.*
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject

@AndroidEntryPoint
class ParentDashboardFragment : Fragment(), OnMapReadyCallback {

    private var _binding: FragmentParentDashboardBinding? = null
    private val binding get() = _binding!!
    private val viewModel: ParentViewModel by viewModels()

    private lateinit var googleMap: GoogleMap
    private lateinit var socket: Socket
    private val studentMarkers = mutableMapOf<String, Marker>()
    private lateinit var notifAdapter: NotificationAdapter

    @Inject lateinit var sessionManager: SessionManager

    // ── Geofence polygon drawn on map ────────────────────────
    private var geofencePolygon: Polygon? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentParentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupMap()
        setupNotifList()
        setupSocket()
        observeViewModel()
        viewModel.loadStudentInfo(sessionManager.linkedStudentId)
    }

    // ─────────────────────────────────────────────────────────
    //  Map
    // ─────────────────────────────────────────────────────────
    private fun setupMap() {
        val mapFragment = childFragmentManager
            .findFragmentById(R.id.map_fragment) as SupportMapFragment
        mapFragment.getMapAsync(this)
    }

    override fun onMapReady(map: GoogleMap) {
        googleMap = map
        googleMap.uiSettings.apply {
            isZoomControlsEnabled = true
            isCompassEnabled = true
        }
        // Load geofence zones from server and draw on map
        viewModel.geofenceZones.observe(viewLifecycleOwner) { zones ->
            zones.forEach { drawGeofence(it) }
        }
        viewModel.loadGeofenceZones()
    }

    private fun drawGeofence(zone: GeofenceZone) {
        geofencePolygon?.remove()
        val options = PolygonOptions()
            .add(
                LatLng(zone.latMin, zone.lngMin),
                LatLng(zone.latMin, zone.lngMax),
                LatLng(zone.latMax, zone.lngMax),
                LatLng(zone.latMax, zone.lngMin),
            )
            .strokeColor(Color.parseColor("#1D9E75"))
            .fillColor(Color.parseColor("#221D9E75"))
            .strokeWidth(3f)
        geofencePolygon = googleMap.addPolygon(options)

        // Center camera on zone
        val center = LatLng(
            (zone.latMin + zone.latMax) / 2,
            (zone.lngMin + zone.lngMax) / 2
        )
        googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(center, 16f))
    }

    private fun updateStudentMarker(studentId: String, lat: Double, lng: Double, inside: Boolean) {
        val position = LatLng(lat, lng)
        val markerColor = if (inside)
            BitmapDescriptorFactory.HUE_GREEN
        else
            BitmapDescriptorFactory.HUE_RED

        val existing = studentMarkers[studentId]
        if (existing != null) {
            existing.position = position
            existing.setIcon(BitmapDescriptorFactory.defaultMarker(markerColor))
        } else {
            val marker = googleMap.addMarker(
                MarkerOptions()
                    .position(position)
                    .title(studentId)
                    .icon(BitmapDescriptorFactory.defaultMarker(markerColor))
            )
            if (marker != null) studentMarkers[studentId] = marker
        }
    }

    // ─────────────────────────────────────────────────────────
    //  Socket.IO — real-time events from backend
    // ─────────────────────────────────────────────────────────
    private fun setupSocket() {
        val opts = IO.Options.builder()
            .setAuth(mapOf("token" to sessionManager.authToken))
            .build()
        socket = IO.socket("http://10.0.2.2:3000", opts)

        socket.on("location_update") { args ->
            val json = args[0] as JSONObject
            val studentId = json.getString("studentId")
            val lat       = json.getDouble("lat")
            val lng       = json.getDouble("lng")
            val inside    = json.getBoolean("inside")
            requireActivity().runOnUiThread {
                updateStudentMarker(studentId, lat, lng, inside)
                updateStatusBadge(inside)
            }
        }

        socket.on("breach_alert") { args ->
            val json      = args[0] as JSONObject
            val studentId = json.getString("studentId")
            requireActivity().runOnUiThread {
                addNotification(
                    type      = NotifType.BREACH,
                    title     = "Geofence breach",
                    message   = "$studentId has left the campus zone",
                )
                binding.statusBadge.apply {
                    text = "$studentId left campus"
                    setBackgroundColor(Color.parseColor("#FCEBEB"))
                    setTextColor(Color.parseColor("#A32D2D"))
                }
            }
        }

        socket.on("sos_alert") { args ->
            val json      = args[0] as JSONObject
            val studentId = json.getString("studentId")
            val lat       = json.getDouble("lat")
            val lng       = json.getDouble("lng")
            requireActivity().runOnUiThread {
                addNotification(
                    type    = NotifType.SOS,
                    title   = "SOS alert",
                    message = "$studentId needs help — tap to see location",
                    action  = { googleMap.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lng), 17f)) }
                )
            }
        }

        socket.on("attendance_update") { args ->
            val json      = args[0] as JSONObject
            val studentId = json.getString("studentId")
            val type      = json.getString("type")
            requireActivity().runOnUiThread {
                addNotification(
                    type    = NotifType.ATTENDANCE,
                    title   = "Attendance",
                    message = "$studentId ${if (type == "entry") "entered" else "left"} campus"
                )
            }
        }

        socket.connect()
    }

    // ─────────────────────────────────────────────────────────
    //  Notifications RecyclerView
    // ─────────────────────────────────────────────────────────
    private fun setupNotifList() {
        notifAdapter = NotificationAdapter()
        binding.notifRecycler.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = notifAdapter
        }
    }

    private fun addNotification(
        type: NotifType,
        title: String,
        message: String,
        action: (() -> Unit)? = null
    ) {
        val fmt   = SimpleDateFormat("hh:mm a", Locale.getDefault())
        val notif = NotificationItem(
            type    = type,
            title   = title,
            message = message,
            time    = fmt.format(Date()),
            action  = action
        )
        notifAdapter.addItem(notif)
        binding.notifRecycler.smoothScrollToPosition(0)
    }

    private fun updateStatusBadge(inside: Boolean) {
        binding.statusBadge.apply {
            if (inside) {
                text = "On campus"
                setBackgroundColor(Color.parseColor("#EAF3DE"))
                setTextColor(Color.parseColor("#3B6D11"))
            } else {
                text = "Off campus"
                setBackgroundColor(Color.parseColor("#FCEBEB"))
                setTextColor(Color.parseColor("#A32D2D"))
            }
        }
    }

    private fun observeViewModel() {
        viewModel.studentInfo.observe(viewLifecycleOwner) { student ->
            binding.studentName.text = student.name
            binding.studentId.text   = student.rollNumber
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        socket.disconnect()
        _binding = null
    }
}

// ─────────────────────────────────────────────────────────────
//  NotificationAdapter.kt
// ─────────────────────────────────────────────────────────────
enum class NotifType { BREACH, SOS, ATTENDANCE, MESSAGE }

data class NotificationItem(
    val type: NotifType,
    val title: String,
    val message: String,
    val time: String,
    val action: (() -> Unit)? = null
)

class NotificationAdapter : RecyclerView.Adapter<NotificationAdapter.VH>() {

    private val items = mutableListOf<NotificationItem>()

    fun addItem(item: NotificationItem) {
        items.add(0, item)
        notifyItemInserted(0)
    }

    inner class VH(val view: View) : RecyclerView.ViewHolder(view) {
        // Bind to your item_notification.xml layout
        // The layout has: tvTitle, tvMessage, tvTime, cardRoot
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_notification, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        // holder.view.tvTitle.text   = item.title
        // holder.view.tvMessage.text = item.message
        // holder.view.tvTime.text    = item.time
        // Color code the card based on item.type

        val bgColor = when (item.type) {
            NotifType.BREACH     -> "#FCEBEB"
            NotifType.SOS        -> "#FAEEDA"
            NotifType.ATTENDANCE -> "#EAF3DE"
            NotifType.MESSAGE    -> "#E6F1FB"
        }
        // holder.view.cardRoot.setCardBackgroundColor(Color.parseColor(bgColor))

        item.action?.let { action ->
            holder.view.setOnClickListener { action() }
        }
    }

    override fun getItemCount() = items.size
}

// ─────────────────────────────────────────────────────────────
//  FCM push handler — MyFirebaseMessagingService.kt
// ─────────────────────────────────────────────────────────────
class MyFirebaseMessagingService :
    com.google.firebase.messaging.FirebaseMessagingService() {

    override fun onMessageReceived(remoteMessage: com.google.firebase.messaging.RemoteMessage) {
        val type  = remoteMessage.data["type"] ?: return
        val title = remoteMessage.notification?.title ?: "Alert"
        val body  = remoteMessage.notification?.body  ?: ""

        val channelId = when (type) {
            "sos"        -> "sos_channel"
            "breach"     -> "breach_channel"
            "attendance" -> "attendance_channel"
            else         -> "general_channel"
        }

        val builder = android.app.Notification.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)

        val manager = getSystemService(android.app.NotificationManager::class.java)
        manager.notify(System.currentTimeMillis().toInt(), builder.build())
    }

    override fun onNewToken(token: String) {
        // Send token to backend
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ApiClient.instance.registerFCMToken(mapOf("token" to token))
            } catch (_: Exception) {}
        }
    }
}
