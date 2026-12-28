package com.example.bbettercalendar.ui.progress;

import android.content.Intent;

import androidx.annotation.NonNull;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.stats.ConsentRecord;
import com.example.bbettercalendar.ui.permissions.PermissionDisclosureDialog;
import com.example.bbettercalendar.usage.UsageAccess;

import dagger.hilt.android.AndroidEntryPoint;

/** Explicación del acceso al uso, antes de Ajustes -> Acceso de uso. */
@AndroidEntryPoint
public class UsageDisclosureDialog extends PermissionDisclosureDialog {

    @NonNull
    @Override
    protected Content content() {
        return new Content(R.drawable.ic_monitoring_24, R.string.usage_disclosure_title,
                R.string.usage_disclosure_body, R.string.usage_disclosure_sees,
                R.string.usage_disclosure_sees_not, R.string.usage_disclosure_steps,
                R.string.usage_disclosure_foot, R.string.usage_disclosure_continue,
                R.string.usage_disclosure_done);
    }

    @Override
    protected boolean isGranted() {
        return UsageAccess.hasUsageAccess(requireContext());
    }

    @NonNull
    @Override
    protected Intent settingsIntent() {
        return UsageAccess.usageAccessSettingsIntent();
    }

    @NonNull
    @Override
    protected String consentKey() {
        return ConsentRecord.KEY_USAGE_ACCESS;
    }

    @Override
    protected int consentVersion() {
        return ConsentRecord.USAGE_ACCESS_DISCLOSURE_VERSION;
    }
}
