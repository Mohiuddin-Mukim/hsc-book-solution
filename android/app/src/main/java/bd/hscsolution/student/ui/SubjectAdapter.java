package bd.hscsolution.student.ui;

import android.view.*;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import bd.hscsolution.student.R;
import bd.hscsolution.student.content.CatalogModels;
import java.util.List;

public final class SubjectAdapter extends RecyclerView.Adapter<SubjectAdapter.VH> {
    public interface Listener { void onClick(CatalogModels.SubjectItem item); }
    private static final int[] TILES = {R.drawable.bg_icon_tile, R.drawable.bg_icon_tile_secondary, R.drawable.bg_icon_tile_accent};
    private static final int[] TINTS = {R.color.on_primary_container, R.color.on_secondary_container, R.color.on_accent_container};
    private final Listener listener; private List<CatalogModels.SubjectItem> items = List.of();
    public SubjectAdapter(Listener listener) { this.listener = listener; }
    public void submit(List<CatalogModels.SubjectItem> v) { items = v == null ? List.of() : v; notifyDataSetChanged(); }
    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup p,int t){return new VH(LayoutInflater.from(p.getContext()).inflate(R.layout.item_subject,p,false));}
    @Override public void onBindViewHolder(@NonNull VH h,int i){
        var x=items.get(i);
        h.title.setText(x.name()); h.meta.setText(x.code());
        h.icon.setBackgroundResource(TILES[i % TILES.length]);
        h.icon.setColorFilter(h.itemView.getContext().getColor(TINTS[i % TINTS.length]));
        h.itemView.setOnClickListener(v->listener.onClick(x));
    }
    @Override public int getItemCount(){return items.size();}
    static final class VH extends RecyclerView.ViewHolder { final TextView title,meta; final ImageView icon; VH(View v){super(v);title=v.findViewById(R.id.itemTitle);meta=v.findViewById(R.id.itemMeta);icon=v.findViewById(R.id.itemIcon);}}
}
