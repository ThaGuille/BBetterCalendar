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
import android.widget.TextView;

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
 * La hoja tiene un alto maximo (la lista se desplaza dentro) y siempre un boton de cierre a la
 * vista: «Listo» con la lista, «Ahora no» sin permiso.
 */
@AndroidEntryPoint
public class DeviceCalendarsSheet extends BottomSheetDialogFragment {

    public static final String TAG = "deviceCalendarsSheet";
    /** Alto maximo de la hoja, como fraccion de la pantalla. */
    private static final float MAX_HEIGHT_FRACTION = 0.64f;

    private DeviceCalendarsViewModel viewModel;
    private DeviceCalendarAdapter adapter;
    private View connectGroup;
    private View deniedGroup;
    private View listGroup;
    private View listEmpty;
    private View doneButton;
    private View notNowButton;
    private TextView countView;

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
        doneButton = view.findViewById(R.id.deviceCalendarDone);
        notNowButton = view.findViewById(R.id.deviceCalendarNotNow);
        countView = view.findViewById(R.id.deviceCalendarsCount);
        doneButton.setOnClickListener(v -> dismiss());
        notNowButton.setOnClickListener(v -> dismiss());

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
            // Nunca hasta el tope: con muchos calendarios la hoja tapaba la pantalla entera y no se
            // leia como una hoja que se baja. Con el tope, el calendario sigue viendose detras y la
            // lista se desplaza dentro.
            int screen = getResources().getDisplayMetrics().heightPixels;
            behavior.setMaxHeight(Math.round(screen * MAX_HEIGHT_FRACTION));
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
        doneButton.setVisibility(state.granted ? View.VISIBLE : View.GONE);
        notNowButton.setVisibility(state.granted ? View.GONE : View.VISIBLE);
        int total = 0;
        int shown = 0;
        for (DeviceCalendarRow row : state.rows) {
            if (row.type != DeviceCalendarRow.TYPE_CALENDAR) continue;
            total++;
            if (row.checked) shown++;
        }
        countView.setVisibility(state.granted && total > 0 ? View.VISIBLE : View.GONE);
        countView.setText(getString(R.string.calendar_device_count, shown, total));
        adapter.submitList(state.rows);
    }

    private void openAppSettings() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", requireContext().getPackageName(), null));
        startActivity(intent);
    }
}
