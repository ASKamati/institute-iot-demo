package com.institute.app.ui.attendance

import android.graphics.Color
import android.os.Bundle
import android.view.*
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.institute.app.R

data class AttendanceItem(
    val studentId: String,
    val name: String,
    val status: String,
    val time: String
)

class AttendanceFragment : Fragment() {

    private val mockAttendance = listOf(
        AttendanceItem("STU001", "Ravi K.",   "Present", "8:42 AM"),
        AttendanceItem("STU002", "Priya M.",  "Present", "8:45 AM"),
        AttendanceItem("STU003", "Arun S.",   "Absent",  "--"),
        AttendanceItem("STU004", "Neha P.",   "Present", "8:50 AM"),
        AttendanceItem("STU005", "Vikram D.", "Present", "9:00 AM"),
    )

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_attendance, container, false)

        val presentCount = mockAttendance.count { it.status == "Present" }
        val absentCount  = mockAttendance.count { it.status == "Absent" }

        view.findViewById<TextView>(R.id.tv_present_count).text = "$presentCount"
        view.findViewById<TextView>(R.id.tv_absent_count).text  = "$absentCount"

        val recycler = view.findViewById<RecyclerView>(R.id.attendance_recycler)
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = AttendanceAdapter(mockAttendance)

        return view
    }
}

class AttendanceAdapter(private val items: List<AttendanceItem>) :
    RecyclerView.Adapter<AttendanceAdapter.VH>() {

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        val tvAvatar: TextView  = view.findViewById(R.id.tv_avatar)
        val tvName: TextView    = view.findViewById(R.id.tv_student_name)
        val tvId: TextView      = view.findViewById(R.id.tv_student_id)
        val tvStatus: TextView  = view.findViewById(R.id.tv_student_status)
        val statusCard: androidx.cardview.widget.CardView = view.findViewById(R.id.status_card)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_student, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.tvAvatar.text = item.name.first().toString()
        holder.tvName.text   = item.name
        holder.tvId.text     = "${item.studentId} · ${item.time}"
        holder.tvStatus.text = item.status

        val color = if (item.status == "Present") "#27AE60" else "#E74C3C"
        holder.statusCard.setCardBackgroundColor(Color.parseColor(color))
    }

    override fun getItemCount() = items.size
}