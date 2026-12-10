package com.wiremit.transfers.ui

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.color.DynamicColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.wiremit.transfers.R
import com.wiremit.transfers.data.CustomerDto
import com.wiremit.transfers.data.RecipientDto
import com.wiremit.transfers.data.RetrofitTransferRepository
import com.wiremit.transfers.data.TransferDto
import com.wiremit.transfers.databinding.ActivityMainBinding
import com.wiremit.transfers.databinding.DialogCreateCustomerBinding
import com.wiremit.transfers.databinding.DialogCreateRecipientBinding
import com.wiremit.transfers.databinding.DialogCreateTransferBinding
import com.wiremit.transfers.databinding.DialogServerUrlBinding
import com.wiremit.transfers.databinding.DialogTransferDetailBinding
import com.wiremit.transfers.databinding.RowDetailBinding
import com.wiremit.transfers.domain.FeeCalculator
import com.wiremit.transfers.util.FormatUtils
import kotlinx.coroutines.launch
import kotlin.getValue
import java.math.BigDecimal

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var adapter: TransferAdapter
    private var lastCustomersRendered: List<CustomerDto> = emptyList()

    private val prefs by lazy { getSharedPreferences("wiremit_prefs", Context.MODE_PRIVATE) }

    private val viewModel: TransferViewModel by viewModels {
        val savedUrl = prefs.getString("api_base_url", getString(R.string.default_base_url))
            ?: getString(R.string.default_base_url)
        TransferViewModel.Factory(RetrofitTransferRepository(savedUrl))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        DynamicColors.applyToActivitiesIfAvailable(application)
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupRecyclerView()
        setupListeners()
        observeState()
        viewModel.loadInitialData()
    }

    private fun setupRecyclerView() {
        adapter = TransferAdapter(
            onItemClick = { t -> viewModel.inspectTransfer(t.id) },
            onCancelClick = { t -> confirmCancelTransfer(t) }
        )
        binding.transfersRecyclerView.layoutManager = LinearLayoutManager(this)
        binding.transfersRecyclerView.adapter = adapter
    }

    private fun setupListeners() {
        binding.swipeRefresh.setOnRefreshListener { viewModel.refresh() }
        binding.healthContainer.setOnClickListener {
            Snackbar.make(binding.root, "Checking API…", Snackbar.LENGTH_SHORT).show()
            viewModel.refresh()
        }

        binding.statusChipGroup.setOnCheckedStateChangeListener { _, ids ->
            val filter = when (ids.firstOrNull()) {
                R.id.chipPending -> "PENDING"
                R.id.chipPaid -> "PAID"
                R.id.chipFailed -> "FAILED"
                R.id.chipCancelled -> "CANCELLED"
                else -> null
            }
            viewModel.setStatusFilter(filter)
        }

        binding.newTransferFab.setOnClickListener { openCreateTransferSheet() }
        binding.addCustomerButton.setOnClickListener { openCreateCustomerDialog() }
        binding.emptyActionButton.setOnClickListener {
            if (viewModel.uiState.value.customers.isEmpty()) openCreateCustomerDialog()
            else openCreateTransferSheet()
        }
        binding.settingsButton.setOnClickListener { openServerUrlDialog() }
        binding.errorDismiss.setOnClickListener { viewModel.clearError() }
    }

    private fun observeState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    binding.swipeRefresh.isRefreshing = state.isLoading
                    renderHealth(state.isHealthy)
                    renderSummary(state)
                    renderCustomersDropdown(state.customers, state.selectedCustomer)

                    adapter.submitList(state.transfers)

                    val noCustomers = state.customers.isEmpty() && !state.isLoading
                    val showEmpty = noCustomers || (!state.isLoading && state.transfers.isEmpty())
                    binding.emptyState.visibility = if (showEmpty) View.VISIBLE else View.GONE
                    if (showEmpty) {
                        binding.emptyTitle.text = if (noCustomers)
                            getString(R.string.no_customers_title) else getString(R.string.empty_title)
                        binding.emptySubtitle.text = if (noCustomers)
                            getString(R.string.no_customers_subtitle) else getString(R.string.empty_subtitle)
                        binding.emptyActionButton.text = if (noCustomers)
                            getString(R.string.add_customer) else getString(R.string.empty_action)
                    }

                    if (state.errorMessage != null) {
                        binding.errorBannerText.text = state.errorMessage
                        binding.errorBanner.visibility = View.VISIBLE
                    } else {
                        binding.errorBanner.visibility = View.GONE
                    }

                    state.snackbarMessage?.let { msg ->
                        Snackbar.make(binding.root, msg, Snackbar.LENGTH_SHORT).show()
                        viewModel.consumeSnackbar()
                    }

                    state.inspectedTransfer?.let { t ->
                        showTransferDetailDialog(t)
                        viewModel.clearInspectedTransfer()
                    }
                }
            }
        }
    }

    private fun renderHealth(isHealthy: Boolean?) {
        val (label, dotColorRes) = when (isHealthy) {
            true -> getString(R.string.health_ok) to R.color.health_ok
            false -> getString(R.string.health_bad) to R.color.health_bad
            null -> getString(R.string.health_checking) to R.color.health_unknown
        }
        binding.healthBadge.text = label
        binding.healthContainer.contentDescription = label
        (binding.healthDot.background?.mutate() as? GradientDrawable)
            ?.setColor(ContextCompat.getColor(this, dotColorRes))
    }

    private fun renderSummary(state: TransfersUiState) {
        val s = state.summary
        binding.summarySentText.text = FormatUtils.money(s.totalThisMonth)
        val customer = state.selectedCustomer
        binding.summaryAvatar.text = customer?.let { FormatUtils.initials(it.fullName) } ?: "?"
        val breakdown = getString(R.string.summary_sent_format,
            FormatUtils.money(s.totalThisMonth), s.transferCountThisMonth)
        binding.summaryBreakdownText.text = if (s.pendingCount > 0)
            "$breakdown · ${getString(R.string.summary_pending_format, s.pendingCount)}"
        else breakdown
        if (s.pendingCount > 0) {
            binding.summaryPendingBadge.visibility = View.VISIBLE
            binding.summaryPendingBadge.text = getString(R.string.summary_pending_format, s.pendingCount)
        } else binding.summaryPendingBadge.visibility = View.GONE
    }

    private fun renderCustomersDropdown(customers: List<CustomerDto>, selected: CustomerDto?) {
        if (customers != lastCustomersRendered) {
            lastCustomersRendered = customers
            val labels = customers.map { "${it.fullName} (#${it.id})" }
            binding.customerDropdown.setAdapter(
                ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, labels)
            )
            binding.customerDropdown.setOnItemClickListener { _, _, pos, _ ->
                customers.getOrNull(pos)?.let { viewModel.selectCustomer(it) }
            }
        }
        if (selected != null) {
            val text = "${selected.fullName} (#${selected.id})"
            if (binding.customerDropdown.text.toString() != text) {
                binding.customerDropdown.setText(text, false)
            }
        } else {
            binding.customerDropdown.setText("", false)
        }
    }

    private fun openCreateCustomerDialog() {
        val sheet = DialogCreateCustomerBinding.inflate(layoutInflater)
        val dialog = MaterialAlertDialogBuilder(this).setView(sheet.root).create()

        sheet.createCustomerButton.setOnClickListener {
            sheet.customerErrorText.visibility = View.GONE
            val name = sheet.fullNameEditText.text?.toString()?.trim().orEmpty()
            val email = sheet.emailEditText.text?.toString()?.trim().orEmpty()
            val phone = sheet.phoneEditText.text?.toString()?.trim().orEmpty()

            if (name.isBlank() || email.isBlank() || phone.isBlank()) {
                sheet.customerErrorText.text = "All fields are required"
                sheet.customerErrorText.visibility = View.VISIBLE
                return@setOnClickListener
            }
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                sheet.customerErrorText.text = "Enter a valid email address"
                sheet.customerErrorText.visibility = View.VISIBLE
                return@setOnClickListener
            }

            sheet.createCustomerButton.isEnabled = false
            viewModel.createCustomer(
                fullName = name, email = email, phone = phone,
                onSuccess = { dialog.dismiss() },
                onError = { err ->
                    sheet.createCustomerButton.isEnabled = true
                    sheet.customerErrorText.text = err
                    sheet.customerErrorText.visibility = View.VISIBLE
                }
            )
        }
        dialog.show()
    }

    private fun openCreateRecipientDialog(onCreated: (RecipientDto) -> Unit) {
        val sheet = DialogCreateRecipientBinding.inflate(layoutInflater)
        val dialog = MaterialAlertDialogBuilder(this).setView(sheet.root).create()

        sheet.createRecipientButton.setOnClickListener {
            sheet.recipientErrorText.visibility = View.GONE
            val name = sheet.recipientNameEditText.text?.toString()?.trim().orEmpty()
            val phone = sheet.recipientPhoneEditText.text?.toString()?.trim().orEmpty()
            val country = sheet.recipientCountryEditText.text?.toString()?.trim()
                .takeUnless { it.isNullOrBlank() } ?: "Zimbabwe"

            if (name.isBlank() || phone.isBlank()) {
                sheet.recipientErrorText.text = "Name and phone/account are required"
                sheet.recipientErrorText.visibility = View.VISIBLE
                return@setOnClickListener
            }

            sheet.createRecipientButton.isEnabled = false
            viewModel.createRecipient(
                fullName = name, phoneOrAccount = phone, country = country,
                onSuccess = { created -> dialog.dismiss(); onCreated(created) },
                onError = { err ->
                    sheet.createRecipientButton.isEnabled = true
                    sheet.recipientErrorText.text = err
                    sheet.recipientErrorText.visibility = View.VISIBLE
                }
            )
        }
        dialog.show()
    }

    private fun openCreateTransferSheet() {
        val state = viewModel.uiState.value
        val customer = state.selectedCustomer ?: run {
            Snackbar.make(binding.root, "Add a customer first.", Snackbar.LENGTH_SHORT).show()
            openCreateCustomerDialog()
            return
        }
        if (state.recipients.isEmpty()) {
            MaterialAlertDialogBuilder(this)
                .setTitle("No recipients yet")
                .setMessage("${customer.fullName} has no saved recipients. Add one now?")
                .setNegativeButton("Later", null)
                .setPositiveButton("Add recipient") { _, _ ->
                    openCreateRecipientDialog { _ -> openCreateTransferSheet() }
                }
                .show()
            return
        }

        val dialog = BottomSheetDialog(this)
        val sheet = DialogCreateTransferBinding.inflate(layoutInflater)
        dialog.setContentView(sheet.root)

        sheet.senderLabel.text = "From ${customer.fullName}"
        var selectedRecipient: RecipientDto = state.recipients.first()

        val labels = state.recipients.map { "${it.fullName} · ${it.country}" }
        sheet.recipientDropdown.setAdapter(
            ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, labels)
        )
        sheet.recipientDropdown.setText(labels.first(), false)
        sheet.recipientDropdown.setOnItemClickListener { _, _, pos, _ ->
            state.recipients.getOrNull(pos)?.let { selectedRecipient = it }
        }

        fun refreshPreview(raw: String?) {
            val parsed = raw?.trim()?.toBigDecimalOrNull()
            if (parsed == null) {
                sheet.feePreviewCard.visibility = View.GONE
                sheet.submitTransferButton.isEnabled = false
                sheet.submitTransferButton.text = getString(R.string.send_transfer)
                sheet.amountInputLayout.error = null
                return
            }
            try {
                FeeCalculator.validateAmount(parsed)
                val fee = FeeCalculator.calculateFee(parsed)
                val total = FeeCalculator.calculateTotal(parsed)
                sheet.previewAmountText.text = FormatUtils.money(parsed)
                sheet.feePreviewText.text = FormatUtils.money(fee)
                sheet.totalPreviewText.text = FormatUtils.money(total)
                sheet.feePreviewCard.visibility = View.VISIBLE
                sheet.amountInputLayout.error = null
                sheet.submitTransferButton.isEnabled = true
                sheet.submitTransferButton.text =
                    getString(R.string.sheet_confirm_send, FormatUtils.money(total))
            } catch (ex: IllegalArgumentException) {
                sheet.feePreviewCard.visibility = View.GONE
                sheet.amountInputLayout.error = ex.message
                sheet.submitTransferButton.isEnabled = false
                sheet.submitTransferButton.text = getString(R.string.send_transfer)
            }
        }

        sheet.amountEditText.doAfterTextChanged { refreshPreview(it?.toString()) }

        sheet.addRecipientButton.setOnClickListener {
            dialog.dismiss()
            openCreateRecipientDialog { _ -> openCreateTransferSheet() }
        }

        sheet.submitTransferButton.setOnClickListener {
            sheet.sheetErrorText.visibility = View.GONE
            val amount = sheet.amountEditText.text?.toString()?.trim()?.toBigDecimalOrNull()
            if (amount == null) {
                sheet.sheetErrorText.text = getString(R.string.amount_invalid)
                sheet.sheetErrorText.visibility = View.VISIBLE
                return@setOnClickListener
            }
            sheet.submitTransferButton.isEnabled = false
            sheet.submitTransferButton.text = getString(R.string.sheet_sending)
            viewModel.createTransfer(
                recipientId = selectedRecipient.id,
                amount = amount,
                onSuccess = { dialog.dismiss() },
                onError = { err ->
                    sheet.submitTransferButton.isEnabled = true
                    sheet.submitTransferButton.text = getString(R.string.send_transfer)
                    sheet.sheetErrorText.text = err
                    sheet.sheetErrorText.visibility = View.VISIBLE
                }
            )
        }

        dialog.show()
    }

    private fun confirmCancelTransfer(transfer: TransferDto) {
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.dialog_cancel_title, transfer.id))
            .setMessage(getString(R.string.dialog_cancel_body,
                FormatUtils.money(transfer.amount), transfer.recipientName))
            .setNegativeButton(R.string.dialog_cancel_keep, null)
            .setPositiveButton(R.string.dialog_cancel_confirm) { _, _ ->
                viewModel.cancelTransfer(transfer.id)
            }
            .show()
    }

    private fun showTransferDetailDialog(transfer: TransferDto) {
        val b = DialogTransferDetailBinding.inflate(layoutInflater)
        b.dialogTitle.text = getString(R.string.detail_title, transfer.id)
        b.dialogStatus.text = transfer.status
        val (bg, fg) = when (transfer.status) {
            "PENDING" -> R.color.status_pending_bg to R.color.status_pending_fg
            "PAID" -> R.color.status_paid_bg to R.color.status_paid_fg
            "FAILED" -> R.color.status_failed_bg to R.color.status_failed_fg
            else -> R.color.status_cancelled_bg to R.color.status_cancelled_fg
        }
        b.dialogStatus.setTextColor(ContextCompat.getColor(this, fg))
        (b.dialogStatus.background?.mutate() as? GradientDrawable)
            ?.setColor(ContextCompat.getColor(this, bg))
        b.dialogAmount.text = FormatUtils.money(transfer.total)
        b.dialogTotalNote.text =
            "${FormatUtils.money(transfer.amount)} + ${FormatUtils.money(transfer.fee)} fee"

        fun setRow(row: RowDetailBinding, label: String, value: String) {
            row.label.text = label
            row.value.text = value
        }
        setRow(b.rowFrom, getString(R.string.detail_from), transfer.customerName)
        setRow(b.rowTo, getString(R.string.detail_to), transfer.recipientName)
        setRow(b.rowCreated, getString(R.string.detail_created),
            FormatUtils.relativeTime(transfer.createdAt))

        b.dialogCancelButton.visibility =
            if (transfer.status == "PENDING") View.VISIBLE else View.GONE

        val dialog = MaterialAlertDialogBuilder(this).setView(b.root).create()
        b.dialogCancelButton.setOnClickListener {
            dialog.dismiss(); confirmCancelTransfer(transfer)
        }
        b.dialogCloseButton.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun openServerUrlDialog() {
        val db = DialogServerUrlBinding.inflate(layoutInflater)
        db.baseUrlEditText.setText(viewModel.currentBaseUrl())

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.api_settings)
            .setView(db.root)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save & reconnect") { _, _ ->
                val url = db.baseUrlEditText.text?.toString()?.trim().orEmpty()
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    prefs.edit().putString("api_base_url", url).apply()
                    viewModel.updateBaseUrl(url)
                } else {
                    Snackbar.make(binding.root,
                        "URL must start with http:// or https://",
                        Snackbar.LENGTH_SHORT).show()
                }
            }
            .create()

        db.resetButton.setOnClickListener {
            db.baseUrlEditText.setText(getString(R.string.default_base_url))
        }

        db.testButton.setOnClickListener {
            val url = db.baseUrlEditText.text?.toString()?.trim().orEmpty()
            db.testResultText.visibility = View.VISIBLE
            db.testResultText.text = getString(R.string.server_testing)
            db.testResultText.setTextColor(ContextCompat.getColor(this, R.color.wiremit_text_secondary))
            lifecycleScope.launch {
                val probe = RetrofitTransferRepository(url)
                val ok = probe.checkHealth().getOrDefault(false)
                if (ok) {
                    db.testResultText.text = getString(R.string.server_ok)
                    db.testResultText.setTextColor(ContextCompat.getColor(this@MainActivity, R.color.health_ok))
                } else {
                    db.testResultText.text = getString(R.string.server_fail, "unreachable")
                    db.testResultText.setTextColor(ContextCompat.getColor(this@MainActivity, R.color.health_bad))
                }
            }
        }

        dialog.show()
    }
}