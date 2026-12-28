package com.example.bbettercalendar.ui.focus;

import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.ListPopupWindow;
import androidx.core.content.ContextCompat;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.feedback.HapticFeedback;
import com.example.bbettercalendar.sound.FocusSound;
import com.example.bbettercalendar.sound.FocusSoundController;

/** Sonido de fondo en Focus: el icono lo activa o desactiva y el nombre abre el desplegable. */
final class FocusSoundPill {

    interface Listener {
        void onToggleSound();

        void onSoundChosen(@NonNull FocusSound sound);
    }

    private final View row;
    private final ImageButton toggle;
    private final View picker;
    private final TextView name;
    private final Listener listener;
    @Nullable private FocusSoundController.State state;
    @Nullable private ListPopupWindow menu;

    FocusSoundPill(@NonNull View root, @NonNull Listener listener) {
        this.listener = listener;
        row = root.findViewById(R.id.focusSoundRow);
        toggle = root.findViewById(R.id.focusSoundToggle);
        picker = root.findViewById(R.id.focusSoundPicker);
        name = root.findViewById(R.id.focusSoundName);
        toggle.setOnClickListener(v -> {
            HapticFeedback.lightTap(v);
            listener.onToggleSound();
        });
        picker.setOnClickListener(v -> openMenu());
    }

    void render(@NonNull FocusSoundController.State state) {
        this.state = state;
        String label = row.getContext().getString(state.sound.nameRes);
        toggle.setImageResource(state.enabled ? R.drawable.ic_music_note_24 : R.drawable.ic_music_off_24);
        toggle.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(row.getContext(),
                state.enabled ? R.color.bb_sanct_primary : R.color.bb_sanct_on_surface_muted)));
        toggle.setContentDescription(row.getContext().getString(
                state.enabled ? R.string.focus_sound_turn_off : R.string.focus_sound_turn_on));
        name.setText(label);
        name.setTextColor(ContextCompat.getColor(row.getContext(),
                state.enabled ? R.color.bb_sanct_on_surface : R.color.bb_sanct_on_surface_muted));
        picker.setContentDescription(
                row.getContext().getString(R.string.focus_sound_pick_desc, label));
    }

    private void openMenu() {
        if (state == null || (menu != null && menu.isShowing())) {
            return;
        }
        ListPopupWindow popup = new ListPopupWindow(row.getContext());
        popup.setAnchorView(row);
        popup.setModal(true);
        int width = row.getResources().getDimensionPixelSize(R.dimen.focus_sound_menu_width);
        popup.setWidth(width);
        popup.setHorizontalOffset((row.getWidth() - width) / 2);
        popup.setBackgroundDrawable(ContextCompat.getDrawable(row.getContext(), R.drawable.bg_sanct_menu));
        popup.setAdapter(new Adapter(state.sound));
        popup.setOnItemClickListener((parent, view, position, id) -> {
            HapticFeedback.lightTap(view);
            popup.dismiss();
            listener.onSoundChosen(FocusSound.values()[position]);
        });
        menu = popup;
        popup.show();
        popup.setSelection(state.sound.ordinal());
    }

    void release() {
        if (menu != null) {
            menu.dismiss();
            menu = null;
        }
    }

    private static final class Adapter extends BaseAdapter {
        private final FocusSound chosen;

        Adapter(FocusSound chosen) {
            this.chosen = chosen;
        }

        @Override
        public int getCount() {
            return FocusSound.values().length;
        }

        @Override
        public Object getItem(int position) {
            return FocusSound.values()[position];
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, @Nullable View reused, @NonNull ViewGroup parent) {
            View item = reused != null ? reused : LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_focus_sound, parent, false);
            FocusSound sound = FocusSound.values()[position];
            ((TextView) item.findViewById(R.id.focusSoundItemName)).setText(sound.nameRes);
            TextView hint = item.findViewById(R.id.focusSoundItemHint);
            hint.setVisibility(sound.hintRes == 0 ? View.GONE : View.VISIBLE);
            if (sound.hintRes != 0) {
                hint.setText(sound.hintRes);
            }
            item.findViewById(R.id.focusSoundItemCheck)
                    .setVisibility(sound == chosen ? View.VISIBLE : View.INVISIBLE);
            item.setSelected(sound == chosen);
            return item;
        }
    }
}
