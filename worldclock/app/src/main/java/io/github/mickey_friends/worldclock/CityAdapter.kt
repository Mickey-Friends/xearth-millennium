package io.github.mickey_friends.worldclock

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Filter
import java.util.Locale

/** Suggestions looked up as the user types, on the filter's own thread. */
class CityAdapter(context: Context) : ArrayAdapter<Choice>(context, android.R.layout.simple_list_item_1) {
    private val app = context.applicationContext
    private var items: List<Choice> = emptyList()

    override fun getCount() = items.size

    override fun getItem(position: Int) = items[position]

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
        super.getView(position, convertView, parent)

    private val lookup = object : Filter() {
        override fun performFiltering(typed: CharSequence?): FilterResults {
            val found = Gazetteer.get(app).search(typed?.toString().orEmpty(), Locale.getDefault().country)
            return FilterResults().apply { values = found; count = found.size }
        }

        override fun publishResults(typed: CharSequence?, results: FilterResults) {
            @Suppress("UNCHECKED_CAST")
            items = results.values as? List<Choice> ?: emptyList()
            if (items.isEmpty()) notifyDataSetInvalidated() else notifyDataSetChanged()
        }
    }

    override fun getFilter(): Filter = lookup
}
