package com.avante.launcher.ui.apps

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Window
import android.view.WindowManager
import androidx.appcompat.app.AppCompatDialog
import androidx.core.content.ContextCompat
import com.avante.launcher.R
import com.avante.launcher.data.model.GanjilGenapStatus
import com.avante.launcher.databinding.DialogGanjilGenapBinding
import com.avante.launcher.ui.theme.PaletteColors
import com.avante.launcher.ui.theme.PaletteThemeManager
import kotlin.math.roundToInt

/**
 * Centered M3 pastel sheet displaying Jakarta Ganjil/Genap status for the configured vehicle plate,
 * today's date & parity, weekend exemption, and permission to drive through GaGe corridors.
 */
class GanjilGenapDialog(
    context: Context,
    private val status: GanjilGenapStatus,
    private val colors: PaletteColors? = null,
    private val onOpenSettings: () -> Unit = {}
) : AppCompatDialog(context) {

    private lateinit var binding: DialogGanjilGenapBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportRequestWindowFeature(Window.FEATURE_NO_TITLE)
        binding = DialogGanjilGenapBinding.inflate(layoutInflater)
        setContentView(binding.root)

        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT
            )
            setDimAmount(0.36f)
        }

        bindStatus()
        applyPaletteIfPresent()

        binding.btnCloseGage.setOnClickListener { dismiss() }
        binding.btnConfirmGage.setOnClickListener { dismiss() }
        binding.btnOpenCarSettings.setOnClickListener {
            dismiss()
            onOpenSettings()
        }
    }

    private fun bindStatus() {
        binding.tvGageTitleDate.text = status.formattedDate.ifBlank {
            context.getString(R.string.gage_sheet_kicker)
        }

        val plateParity = context.getString(
            if (status.isPlateOdd) R.string.gage_parity_odd else R.string.gage_parity_even
        )
        val dateParity = context.getString(
            if (status.isDateOdd) R.string.gage_parity_odd else R.string.gage_parity_even
        )

        binding.tvGageStatusBadge.text = status.summaryLabel
        binding.tvGagePlateValue.text = "${status.plate} (Digit ${status.lastDigit} • $plateParity)"
        binding.tvGageDateParityValue.text = if (status.isWeekend) {
            "Tanggal $dateParity • Akhir Pekan (Bebas GaGe)"
        } else {
            "Tanggal $dateParity • Hari Kerja"
        }
        binding.tvGageDetail.text = status.detailText
    }

    private fun applyPaletteIfPresent() {
        val c = colors
        if (c == null) {
            when {
                status.isWeekend -> {
                    binding.tvGageStatusBadge.setBackgroundResource(R.drawable.bg_pill_secondary_container)
                    binding.tvGageStatusBadge.setTextColor(
                        ContextCompat.getColor(context, R.color.md_on_secondary_container)
                    )
                }
                status.isAllowedToday -> {
                    binding.tvGageStatusBadge.setBackgroundResource(R.drawable.bg_pill_primary_container)
                    binding.tvGageStatusBadge.setTextColor(
                        ContextCompat.getColor(context, R.color.md_on_primary_container)
                    )
                }
                else -> {
                    binding.tvGageStatusBadge.setBackgroundResource(R.drawable.bg_pill_error_container)
                    binding.tvGageStatusBadge.setTextColor(
                        ContextCompat.getColor(context, R.color.md_on_error_container)
                    )
                }
            }
            return
        }

        val radiusPx = context.resources.getDimension(R.dimen.sheet_radius)
        val strokePx = context.resources.displayMetrics.density.roundToInt().coerceAtLeast(1)
        binding.sheetGageCard.background = PaletteThemeManager.roundedDrawable(
            fillColor = c.elevated,
            cornerRadiusPx = radiusPx,
            strokeColor = c.outlineVariant,
            strokeWidthPx = strokePx
        )

        binding.tvGageKicker.setTextColor(c.primary)
        binding.tvGageTitleDate.setTextColor(c.onSurface)
        binding.btnCloseGage.imageTintList = ColorStateList.valueOf(c.onSurfaceVariant)

        binding.tvGageStatusLabel.setTextColor(c.onSurfaceVariant)
        binding.tvGagePlateLabel.setTextColor(c.onSurfaceVariant)
        binding.tvGageDateParityLabel.setTextColor(c.onSurfaceVariant)
        binding.tvGageHoursLabel.setTextColor(c.onSurfaceVariant)

        binding.tvGagePlateValue.setTextColor(c.onSurface)
        binding.tvGageDateParityValue.setTextColor(c.onSurface)
        binding.tvGageHoursValue.setTextColor(c.onSurface)
        binding.tvGageDetail.setTextColor(c.onSurfaceVariant)

        binding.dividerGage1.setBackgroundColor(c.outlineVariant)
        binding.dividerGage2.setBackgroundColor(c.outlineVariant)
        binding.dividerGage3.setBackgroundColor(c.outlineVariant)

        val (badgeBg, badgeFg) = when {
            status.isWeekend -> c.secondaryContainer to c.onSecondaryContainer
            status.isAllowedToday -> c.primaryContainer to c.onPrimaryContainer
            else -> c.errorContainer to c.onErrorContainer
        }
        binding.tvGageStatusBadge.background = PaletteThemeManager.pillDrawable(badgeBg)
        binding.tvGageStatusBadge.setTextColor(badgeFg)

        binding.btnOpenCarSettings.background = PaletteThemeManager.pillDrawable(c.containerHigh)
        binding.btnOpenCarSettings.setTextColor(c.onSurface)
        binding.btnConfirmGage.background = PaletteThemeManager.pillDrawable(c.primaryContainer)
        binding.btnConfirmGage.setTextColor(c.onPrimaryContainer)
    }
}
