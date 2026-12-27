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
import com.example.bbettercalendar.devicecalendar.DeviceCalendar;
import com.example.bbettercalendar.devicecalendar.ExportTarget;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.switchmaterial.SwitchMaterial;

import java.util.List;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * Hoja sobre el calendario (sin pantalla nueva) para conectar el calendario del movil: sin permiso
 * una frase y «Conectar» (el permiso se pide solo al pulsarlo), denegado para siempre el acceso a
 * los ajustes de la app, y con permiso la lista de calendarios por cuenta con casilla. Observa con
 * getViewLifecycleOwner(); las casillas se guardan al momento (DeviceCalendarsViewModel). Debajo de la
 * lista, «Guardar mis eventos en el movil»: apagado al principio; encenderlo pide WRITE_CALENDAR y
 * deja elegir el calendario de destino.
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
    private View exportGroup;
    private SwitchMaterial exportSwitch;
    private TextView exportMessage;
    private View exportTargetRow;
    private TextView exportTargetName;
    private boolean bindingExport;
    @Nullable private DeviceCalendarsViewModel.State lastState;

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

    private final ActivityResultLauncher<String> writeLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    turnExportOn();
                    return;
                }
                renderExport();
                if (DeviceCalendarsViewModel.isPermanentDenial(false, rationaleBefore,
                        shouldShowRequestPermissionRationale(Manifest.permission.WRITE_CALENDAR),
                        SystemClock.elapsedRealtime() - requestedAt)) {
                    // El sistema ya no pregunta: solo se puede dar desde los ajustes de la app.
                    openAppSettings();
                }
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

        exportGroup = view.findViewById(R.id.deviceCalendarExportGroup);
        exportSwitch = view.findViewById(R.id.deviceCalendarExportSwitch);
        exportMessage = view.findViewById(R.id.deviceCalendarExportMessage);
        exportTargetRow = view.findViewById(R.id.deviceCalendarExportTarget);
        exportTargetName = view.findViewById(R.id.deviceCalendarExportTargetName);
        exportSwitch.setSaveEnabled(false); // lo pone el estado, no la vista guardada
        exportSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (bindingExport) return;
            if (checked) askForExport(); else viewModel.disableExport();
        });
        exportTargetRow.setOnClickListener(v -> chooseExportTarget());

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
        lastState = state;
        exportGroup.setVisibility(state.granted && total > 0 ? View.VISIBLE : View.GONE);
        renderExport();
    }

    // ---- guardar mis eventos en el movil ----

    private void renderExport() {
        DeviceCalendarsViewModel.State state = lastState;
        if (state == null) return;
        boolean possible = !state.writable.isEmpty();
        boolean on = state.exportTarget != null;
        bindingExport = true;
        exportSwitch.setEnabled(possible);
        exportSwitch.setChecked(on);
        bindingExport = false;
        exportMessage.setText(possible ? R.string.calendar_export_message
                : R.string.calendar_export_none_writable);
        exportTargetRow.setVisibility(on ? View.VISIBLE : View.GONE);
        if (on) exportTargetName.setText(label(state.exportTarget));
    }

    private void askForExport() {
        if (viewModel.canWrite()) {
            turnExportOn();
            return;
        }
        rationaleBefore = shouldShowRequestPermissionRationale(Manifest.permission.WRITE_CALENDAR);
        requestedAt = SystemClock.elapsedRealtime();
        writeLauncher.launch(Manifest.permission.WRITE_CALENDAR);
    }

    /** Se enciende con el calendario propuesto; si hay mas de uno, se pregunta cual en el acto. */
    private void turnExportOn() {
        DeviceCalendar suggested = lastState == null ? null : ExportTarget.suggested(lastState.writable);
        if (suggested == null) {
            renderExport();
            return;
        }
        viewModel.enableExport(suggested.id);
        if (lastState.writable.size() > 1) chooseExportTarget(suggested.id);
    }

    private void chooseExportTarget() {
        if (lastState != null && lastState.exportTarget != null) {
            chooseExportTarget(lastState.exportTarget.id);
        }
    }

    private void chooseExportTarget(long currentId) {
        List<DeviceCalendar> options = lastState.writable;
        String[] names = new String[options.size()];
        int checked = 0;
        for (int i = 0; i < names.length; i++) {
            names[i] = label(options.get(i));
            if (options.get(i).id == currentId) checked = i;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.calendar_export_target_title)
                .setSingleChoiceItems(names, checked, (dialog, which) -> {
                    viewModel.enableExport(options.get(which).id);
                    dialog.dismiss();
                })
                .show();
    }

    /** «Personal · me@gmail.com»; solo el nombre si el calendario se llama como su cuenta. */
    private String label(DeviceCalendar c) {
        String name = c.displayName != null && !c.displayName.isEmpty() ? c.displayName : "?";
        return c.accountName == null || c.accountName.isEmpty() || c.accountName.equals(name)
                ? name : getString(R.string.calendar_agenda_meta, name, c.accountName);
    }

    private void openAppSettings() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", requireContext().getPackageName(), null));
        startActivity(intent);
    }
}
