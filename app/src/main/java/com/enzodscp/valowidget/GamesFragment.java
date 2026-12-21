package com.enzodscp.valowidget;

import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class GamesFragment extends Fragment {

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public GamesFragment() {
        super(R.layout.fragment_games);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        RecyclerView liste = view.findViewById(R.id.listeGames);
        liste.setLayoutManager(new LinearLayoutManager(requireContext()));
        TextView textNombre = view.findViewById(R.id.textNombreGames);

        // La base ne doit jamais être lue sur le thread principal
        Context app = requireContext().getApplicationContext();
        executor.execute(() -> {
            List<GameStats> games = ValoDatabase.get(app).gameDao().toutes();
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                textNombre.setText("HISTORIQUE · " + games.size() + " GAMES");
                liste.setAdapter(new GameAdapter(games));
            });
        });
    }
}