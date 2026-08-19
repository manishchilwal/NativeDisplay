package com.example.nativedisplay;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.clevertap.android.sdk.displayunits.model.CleverTapDisplayUnitContent;

import java.util.List;

/** Slides of a Carousel Native Display, shown in a ViewPager2. */
public class CarouselAdapter extends RecyclerView.Adapter<CarouselAdapter.SlideViewHolder> {

    private final List<CleverTapDisplayUnitContent> contents;
    private final NativeDisplay.ActionClickListener actionClickListener;

    CarouselAdapter(List<CleverTapDisplayUnitContent> contents,
            NativeDisplay.ActionClickListener actionClickListener) {
        this.contents = contents;
        this.actionClickListener = actionClickListener;
    }

    @NonNull
    @Override
    public SlideViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View slide = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_carousel_page, parent, false);
        return new SlideViewHolder(slide);
    }

    @Override
    public void onBindViewHolder(@NonNull SlideViewHolder holder, int position) {
        NativeDisplay.bindContent(holder.itemView, contents.get(position), actionClickListener);
    }

    @Override
    public int getItemCount() {
        return contents.size();
    }

    static class SlideViewHolder extends RecyclerView.ViewHolder {
        SlideViewHolder(@NonNull View itemView) {
            super(itemView);
        }
    }
}
