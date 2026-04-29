package com.institute.app.ui.notifications

import android.graphics.Color
import android.os.Bundle
import android.view.*
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.institute.app.R

data class AlertItem(
    val title: String,
    val message: String,
    val time: String,
    val color: String
)

class NotificationsFragment : Fragment() {

    private val mockAlerts = listOf(
        AlertItem("Geofence Breach", "Arun S. has left the campus zone", "10:45 AM", "#E74C3C"),
        AlertItem("SOS Alert", "STU003 pressed SOS button near Gate 2", "10:30 AM", "#E74C3C"),
        AlertItem("Attendance Marked", "Ravi K. entered campus at 8:42 AM", "8:42 AM", "#27AE60"),
        AlertItem("Attendance Marked", "Priya M. entered campus at 8:45 AM", "8:45 AM", "#27AE60"),
        AlertItem("Message Sent", "Assembly at 10AM broadcast to all gadgets", "9:00 AM", "#F5A623"),
        AlertItem("Attendance Marked", "Neha P. entered campus at 8:50 AM", "8:50 AM", "#27AE60"),
        AlertItem("Attendance Marked", "Vikram D. entered campus at 9:00 AM", "9:00 AM", "#27AE60"),
    )

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_notifications, container, false)
        val recycler = view.findViewById<RecyclerView>(R.id.alerts_recycler)
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = AlertsAdapter(mockAlerts)
        return view
    }
}

class AlertsAdapter(private val alerts: List<AlertItem>) :
    RecyclerView.Adapter<AlertsAdapter.VH>() {

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        val indicator: View     = view.findViewById(R.id.notif_indicator)
        val tvTitle: TextView   = view.findViewById(R.id.tv_notif_title)
        val tvMessage: TextView = view.findViewById(R.id.tv_notif_message)
        val tvTime: TextView    = view.findViewById(R.id.tv_notif_time)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_notification, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val alert = alerts[position]
        holder.tvTitle.text   = alert.title
        holder.tvMessage.text = alert.message
        holder.tvTime.text    = alert.time
        holder.indicator.setBackgroundColor(Color.parseColor(alert.color))
    }

    override fun getItemCount() = alerts.size
}