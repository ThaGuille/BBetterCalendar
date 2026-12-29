package com.example.bbettercalendar.ui.common;

import android.os.Bundle;

import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;

/** Navega sin apilar dos veces el mismo destino: un doble toque llega cuando el primero ya ha navegado. */
public final class NavOnce {

    private NavOnce() {
    }

    public static void to(@NonNull NavController nav, @IdRes int destination, @Nullable Bundle args) {
        NavDestination current = nav.getCurrentDestination();
        if (current != null && current.getId() == destination) {
            return;
        }
        nav.navigate(destination, args);
    }
}
