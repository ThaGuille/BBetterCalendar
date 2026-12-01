package com.example.bbettercalendar.ui.calendar.device;

import android.Manifest;
import android.app.Dialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.bbettercalendar.R;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * Hoja sobre el calendario (sin pantalla nueva) para conectar el calendario del movil: sin permiso
 * una frase y «Conectar» (el permiso se pide solo al pulsarlo), denegado para siempre el acceso a
 * los ajustes de la app, y con permiso la lista de calendarios por cuenta con casilla. Observa con
 * getViewLifecycleOwner(); las casillas se guardan al momento (DeviceCalendarsViewModel).
 */
@AndroidEntryPoint
public class DeviceCalendarsSheet extends BottomSheetDialogFragment {

    public static final String TAG = "deviceCalendarsSheet";

    private DeviceCalendarsViewModel viewModel;
    private DeviceCalendarAdapter adapter;
    private View connectGroup;
    private View deniedGroup;
    private View listGroup;
    private View listEmpty;

    // Estado de la peticion en curso, leido justo antes de lanzarla.
    private boolean rationaleBefore;
    private long requestedAt;

    private final ActivityResultLauncher<String> permissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                // Denegado para siempre solo si el sistema ya no vuelve a preguntar (decision pura).
                boolean permanent = DeviceCalendarsViewModel.isPermanentDenial(granted,
                        rationaleBefore,
                        shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR),
                        SystemClock.elapsedRealtime() - requestedAt);
                viewModel.onPermissionResult(granted, permanent);
            });

    /** Abre la hoja desde el calendario (Mes o Semana); si ya esta abierta no hace nada. */
    public static void show(FragmentManager manager) {
        if (manager.findFragmentByTag(TAG) != null || manager.isStateSaved()) return;
        new DeviceCalendarsSheet().show(manager, TAG);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.sheet_device_calendars, container, false);
        viewModel = new ViewModelProvider(requireActivity()).get(DeviceCalendarsViewModel.class);

        connectGroup = view.findViewById(R.id.deviceCalendarConnectGroup);
        deniedGroup = view.findViewById(R.id.deviceCalendarDenied);
        listGroup = view.findViewById(R.id.deviceCalendarListGroup);
        listEmpty = view.findViewById(R.id.deviceCalendarListEmpty);

        view.findViewById(R.id.deviceCalendarConnect).setOnClickListener(
                v -> {
                    rationaleBefore =
                            shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR);
                    requestedAt = SystemClock.elapsedRealtime();
                    permissionLauncher.launch(Manifest.permission.READ_CALENDAR);
                });
        view.findViewById(R.id.deviceCalendarOpenSettings).setOnClickListener(v -> openAppSettings());

        adapter = new DeviceCalendarAdapter(viewModel::setCalendarVisible);
        RecyclerView list = view.findViewById(R.id.deviceCalendarList);
        list.setLayoutManager(new LinearLayoutManager(getContext()));
        list.setAdapter(adapter);
        // Un tick no debe animar la fila entera: el cambio ya lo ve el usuario en la casilla.
        list.setItemAnimator(null);

        viewModel.getState().observe(getViewLifecycleOwner(), this::render);
        return view;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Dialog dialog = super.onCreateDialog(savedInstanceState);
        if (dialog instanceof BottomSheetDialog) {
            BottomSheetBehavior<?> behavior = ((BottomSheetDialog) dialog).getBehavior();
            behavior.setSkipCollapsed(true);
            behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        }
        return dialog;
    }

    @Override
    public void onResume() {
        super.onResume();
        // Volver de los ajustes del sistema con el permiso concedido: la hoja pasa a la lista.
        viewModel.reload();
    }

    @Override
    public void onDismiss(@NonNull DialogInterface dialog) {
        super.onDismiss(dialog);
        if (viewModel != null) viewModel.reload();
    }

    private void render(@Nullable DeviceCalendarsViewModel.State state) {
        if (state == null) return;
        listGroup.setVisibility(state.granted ? View.VISIBLE : View.GONE);
        deniedGroup.setVisibility(!state.granted && state.deniedForGood ? View.VISIBLE : View.GONE);
        connectGroup.setVisibility(!state.granted && !state.deniedForGood ? View.VISIBLE : View.GONE);
        listEmpty.setVisibility(state.granted && state.rows.isEmpty() ? View.VISIBLE : View.GONE);
        adapter.submitList(state.rows);
    }

    private void openAppSettings() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", requireContext().getPackageName(), null));
        startActivity(intent);
    }
}
