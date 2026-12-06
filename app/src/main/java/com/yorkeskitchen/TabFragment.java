package com.yorkeskitchen;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.yorkeskitchen.core.KitchenData;

import java.util.List;

/** Base for the four tabs: a header, a list of rows and an optional add button. */
public abstract class TabFragment extends Fragment {
    protected LinearLayout header;
    protected TextView empty;
    protected ExtendedFloatingActionButton fab;
    protected final RowAdapter adapter = new RowAdapter();
    /** Redraws when another phone in the household changes something. */
    private final Runnable syncListener = () -> { if (isAdded()) refresh(); };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_list, container, false);
        header = v.findViewById(R.id.header);
        empty = v.findViewById(R.id.empty);
        fab = v.findViewById(R.id.fab);
        RecyclerView list = v.findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);
        setUp();
        return v;
    }

    @Override
    public void onResume() {
        super.onResume();
        Sync.get(requireContext()).addListener(syncListener);
        refresh();
    }

    @Override
    public void onPause() {
        super.onPause();
        Sync.get(requireContext()).removeListener(syncListener);
    }

    /** Build the header and add button. Called once per view. */
    protected abstract void setUp();

    /** Rebuild the list from the data. */
    protected abstract void refresh();

    protected KitchenData data() { return Store.get(requireContext()); }

    protected void save() { Store.save(requireContext()); }

    protected void show(List<Row> rows, String emptyText) {
        adapter.setRows(rows);
        empty.setText(emptyText);
        empty.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
    }

    protected void showFab(String label, View.OnClickListener onClick) {
        fab.setText(label);
        fab.setVisibility(View.VISIBLE);
        fab.setOnClickListener(onClick);
    }
}
