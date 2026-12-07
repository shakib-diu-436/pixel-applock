package com.shakib.applock;

import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.shakib.applock.databinding.ItemAppBinding;

import java.util.ArrayList;
import java.util.List;

public class AppAdapter extends RecyclerView.Adapter<AppAdapter.ViewHolder> {

    public static class AppItem {
        public final String label;
        public final String packageName;
        public final Drawable icon;
        public boolean locked;

        public AppItem(String label, String packageName, Drawable icon, boolean locked) {
            this.label = label;
            this.packageName = packageName;
            this.icon = icon;
            this.locked = locked;
        }
    }

    public interface OnToggleListener {
        void onAppLockToggled(AppItem item, boolean locked);
    }

    private final List<AppItem> visibleItems = new ArrayList<>();
    private final OnToggleListener listener;

    public AppAdapter(OnToggleListener listener) {
        this.listener = listener;
    }

    public void setItems(List<AppItem> items) {
        visibleItems.clear();
        visibleItems.addAll(items);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemAppBinding binding = ItemAppBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false
        );
        return new ViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        AppItem item = visibleItems.get(position);
        holder.binding.ivAppIcon.setImageDrawable(item.icon);
        holder.binding.tvAppName.setText(item.label);
        holder.binding.tvPackageName.setText(item.packageName);

        holder.binding.switchLock.setOnCheckedChangeListener(null);
        holder.binding.switchLock.setChecked(item.locked);
        holder.binding.switchLock.setOnCheckedChangeListener((buttonView, isChecked) -> {
            item.locked = isChecked;
            listener.onAppLockToggled(item, isChecked);
        });

        holder.itemView.setOnClickListener(v -> holder.binding.switchLock.toggle());
    }

    @Override
    public int getItemCount() {
        return visibleItems.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final ItemAppBinding binding;

        ViewHolder(ItemAppBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
