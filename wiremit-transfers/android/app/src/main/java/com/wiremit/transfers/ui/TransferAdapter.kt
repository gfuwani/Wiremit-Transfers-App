package com.wiremit.transfers.ui

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.wiremit.transfers.R
import com.wiremit.transfers.data.TransferDto
import com.wiremit.transfers.databinding.ItemTransferBinding
import com.wiremit.transfers.util.FormatUtils

class TransferAdapter(
    private val onItemClick: (TransferDto) -> Unit,
    private val onCancelClick: (TransferDto) -> Unit
) : ListAdapter<TransferDto, TransferAdapter.TransferViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TransferViewHolder {
        val binding = ItemTransferBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return TransferViewHolder(binding)
    }

    override fun onBindViewHolder(holder: TransferViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class TransferViewHolder(
        private val binding: ItemTransferBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: TransferDto) {
            val ctx = binding.root.context
            binding.avatarText.text = FormatUtils.initials(item.recipientName)
            binding.recipientNameText.text = item.recipientName
            binding.transferMetaText.text = "#${item.id} · ${FormatUtils.relativeTime(item.createdAt)}"
            binding.breakdownText.text =
                "Send ${FormatUtils.money(item.amount)} + fee ${FormatUtils.money(item.fee)}"
            binding.totalAmountText.text = FormatUtils.money(item.total)

            binding.statusBadge.text = item.status
            val (bgRes, fgRes, iconRes) = when (item.status) {
                "PENDING" -> Triple(R.color.status_pending_bg, R.color.status_pending_fg, R.drawable.ic_clock)
                "PAID" -> Triple(R.color.status_paid_bg, R.color.status_paid_fg, R.drawable.ic_check_circle)
                "FAILED" -> Triple(R.color.status_failed_bg, R.color.status_failed_fg, R.drawable.ic_error_circle)
                else -> Triple(R.color.status_cancelled_bg, R.color.status_cancelled_fg, R.drawable.ic_close)
            }
            binding.statusBadge.setTextColor(ContextCompat.getColor(ctx, fgRes))
            binding.statusBadge.setCompoundDrawablesRelativeWithIntrinsicBounds(iconRes, 0, 0, 0)
            binding.statusBadge.compoundDrawableTintList =
                ContextCompat.getColorStateList(ctx, fgRes)
            (binding.statusBadge.background?.mutate() as? GradientDrawable)
                ?.setColor(ContextCompat.getColor(ctx, bgRes))

            binding.cancelButton.visibility =
                if (item.status == "PENDING") View.VISIBLE else View.GONE
            binding.cancelButton.setOnClickListener { onCancelClick(item) }
            binding.root.setOnClickListener { onItemClick(item) }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<TransferDto>() {
        override fun areItemsTheSame(oldItem: TransferDto, newItem: TransferDto): Boolean =
            oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: TransferDto, newItem: TransferDto): Boolean =
            oldItem == newItem
    }
}