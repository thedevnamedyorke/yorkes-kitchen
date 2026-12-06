package com.yorkeskitchen;

import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

/** Base for the simple list screens (history, what can I make, settings). */
public abstract class ListActivity extends AppCompatActivity {
    protected final RowAdapter adapter = new RowAdapter();
    private TextView empty;
    private final Runnable syncListener = this::refresh;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_list);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        empty = findViewById(R.id.empty);
        RecyclerView list = findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Sync.get(this).addListener(syncListener);
        refresh();
    }

    @Override
    protected void onPause() {
        super.onPause();
        Sync.get(this).removeListener(syncListener);
    }

    protected abstract void refresh();

    protected void show(List<Row> rows, String emptyText) {
        adapter.setRows(rows);
        empty.setText(emptyText);
        empty.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
