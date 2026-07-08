package com.wakeupapp.routine

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.wakeupapp.routine.databinding.ItemRoutineBinding

class RoutineAdapter(
    private var items: MutableList<RoutineItem>,
    private var sessionActive: Boolean,
    private var targetTimes: Map<String, Long>,
    private var now: Long,
    private val onDelete: (RoutineItem) -> Unit,
    private val onReorder: (List<RoutineItem>) -> Unit,
    private val onEdit: (RoutineItem) -> Unit,
    private val formatOffsetLabel: (Int, RoutineItem) -> String,
    private val formatTime: (Long) -> String,
    private val formatCountdown: (Long) -> String
) : RecyclerView.Adapter<RoutineAdapter.VH>() {

    inner class VH(val binding: ItemRoutineBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemRoutineBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.binding.tvItemName.text = item.label
        holder.binding.tvVibrateIcon.visibility = if (item.vibrate) View.VISIBLE else View.GONE

        if (sessionActive) {
            val target = targetTimes[item.id] ?: now
            val done = now >= target
            holder.binding.tvItemTime.text = if (done)
                "${formatTime(target)} · 완료" else "${formatTime(target)} · ${formatCountdown(target - now)}"
            holder.binding.btnDelete.visibility = View.INVISIBLE
            holder.binding.ivDrag.visibility = View.INVISIBLE
            holder.binding.root.alpha = if (done) 0.5f else 1f
            holder.binding.btnDelete.setOnClickListener(null)
            holder.binding.root.setOnClickListener(null)
        } else {
            holder.binding.tvItemTime.text = formatOffsetLabel(position, item)
            holder.binding.btnDelete.visibility = View.VISIBLE
            holder.binding.ivDrag.visibility = View.VISIBLE
            holder.binding.root.alpha = 1f
            holder.binding.btnDelete.setOnClickListener { onDelete(item) }
            holder.binding.root.setOnClickListener { onEdit(item) }
        }
    }

    fun updateData(newItems: List<RoutineItem>, active: Boolean, targets: Map<String, Long>, currentNow: Long) {
        items = newItems.toMutableList()
        sessionActive = active
        targetTimes = targets
        now = currentNow
        notifyDataSetChanged()
    }

    fun onItemMove(fromPosition: Int, toPosition: Int): Boolean {
        if (fromPosition < 0 || toPosition < 0 || fromPosition >= items.size || toPosition >= items.size) return false
        val item = items.removeAt(fromPosition)
        items.add(toPosition, item)
        notifyItemMoved(fromPosition, toPosition)
        return true
    }

    fun commitReorder() {
        onReorder(items.toList())
    }
}

class RoutineDragCallback(
    private val adapter: RoutineAdapter,
    private val dragEnabled: () -> Boolean
) : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {

    override fun isLongPressDragEnabled() = dragEnabled()

    override fun onMove(
        recyclerView: RecyclerView,
        viewHolder: RecyclerView.ViewHolder,
        target: RecyclerView.ViewHolder
    ): Boolean {
        return adapter.onItemMove(viewHolder.bindingAdapterPosition, target.bindingAdapterPosition)
    }

    override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}

    override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
        super.clearView(recyclerView, viewHolder)
        adapter.commitReorder()
    }
}
