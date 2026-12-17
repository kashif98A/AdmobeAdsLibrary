package com.lib.admoblib.nativeAds

import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView

/**
 * @author Kashif Ali
 * on 7/11/22.
 */
open class RecyclerViewAdapterWrapper(
    private val wrapped: RecyclerView.Adapter<*>
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    // The wrapped adapter's real type is erased; every adapter accepts a ViewHolder it
    // created itself, so this cast is safe as long as we only hand it its own holders.
    @Suppress("UNCHECKED_CAST")
    private val inner = wrapped as RecyclerView.Adapter<RecyclerView.ViewHolder>

    init {
        // Subclasses may insert extra rows (e.g. ads), so inner positions don't map 1:1 to
        // ours. Forward every change as a full refresh to keep the RecyclerView consistent.
        wrapped.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
            override fun onChanged() = notifyDataSetChanged()
            override fun onItemRangeChanged(positionStart: Int, itemCount: Int) = notifyDataSetChanged()
            override fun onItemRangeChanged(positionStart: Int, itemCount: Int, payload: Any?) = notifyDataSetChanged()
            override fun onItemRangeInserted(positionStart: Int, itemCount: Int) = notifyDataSetChanged()
            override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) = notifyDataSetChanged()
            override fun onItemRangeMoved(fromPosition: Int, toPosition: Int, itemCount: Int) = notifyDataSetChanged()
        })
    }

    /** True if [holder] was created by the wrapped adapter (not by a subclass, e.g. an ad row). */
    protected open fun isWrappedHolder(holder: RecyclerView.ViewHolder): Boolean = true

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return inner.onCreateViewHolder(parent, viewType)
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        inner.onBindViewHolder(holder, position)
    }

    override fun getItemCount(): Int = wrapped.itemCount

    override fun getItemViewType(position: Int): Int = wrapped.getItemViewType(position)

    override fun setHasStableIds(hasStableIds: Boolean) {
        wrapped.setHasStableIds(hasStableIds)
    }

    override fun getItemId(position: Int): Long = wrapped.getItemId(position)

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        if (isWrappedHolder(holder)) inner.onViewRecycled(holder)
    }

    override fun onFailedToRecycleView(holder: RecyclerView.ViewHolder): Boolean {
        return if (isWrappedHolder(holder)) inner.onFailedToRecycleView(holder)
        else super.onFailedToRecycleView(holder)
    }

    override fun onViewAttachedToWindow(holder: RecyclerView.ViewHolder) {
        if (isWrappedHolder(holder)) inner.onViewAttachedToWindow(holder)
    }

    override fun onViewDetachedFromWindow(holder: RecyclerView.ViewHolder) {
        if (isWrappedHolder(holder)) inner.onViewDetachedFromWindow(holder)
    }

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        wrapped.onAttachedToRecyclerView(recyclerView)
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        wrapped.onDetachedFromRecyclerView(recyclerView)
    }

    fun getWrappedAdapter(): RecyclerView.Adapter<*> {
        return wrapped
    }
}
