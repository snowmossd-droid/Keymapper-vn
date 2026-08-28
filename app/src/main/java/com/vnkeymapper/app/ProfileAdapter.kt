package com.vnkeymapper.app

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.vnkeymapper.app.model.GameProfile

class ProfileAdapter(
    private val items: MutableList<GameProfile>,
    private val onEdit: (GameProfile) -> Unit,
    private val onDelete: (GameProfile) -> Unit
) : RecyclerView.Adapter<ProfileAdapter.VH>() {

    class VH(itemView: android.view.View) : RecyclerView.ViewHolder(itemView) {
        val tvAppName: TextView = itemView.findViewById(R.id.tvAppName)
        val tvPackageName: TextView = itemView.findViewById(R.id.tvPackageName)
        val btnEdit: android.widget.Button = itemView.findViewById(R.id.btnEdit)
        val btnDelete: android.widget.Button = itemView.findViewById(R.id.btnDelete)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_profile, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val profile = items[position]
        holder.tvAppName.text = profile.appName.ifBlank { profile.packageName }
        holder.tvPackageName.text = "${profile.buttons.size} nút · ${profile.joysticks.size} joystick"
        holder.btnEdit.setOnClickListener { onEdit(profile) }
        holder.btnDelete.setOnClickListener { onDelete(profile) }
    }

    override fun getItemCount() = items.size

    fun update(newItems: List<GameProfile>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }
}
