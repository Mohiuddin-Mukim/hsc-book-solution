package bd.hscsolution.student.ui;

import android.view.*;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import bd.hscsolution.student.R;
import bd.hscsolution.student.content.CatalogModels;
import java.util.List;
import java.util.Locale;

public final class QuestionAdapter extends RecyclerView.Adapter<QuestionAdapter.VH> {
    public interface OnQuestionClick { void onClick(CatalogModels.PublishedQuestionItem item); }
    private final OnQuestionClick listener;
    private boolean offline;
    private int pageOffset;
    private java.util.Map<String,String> numberLabels = java.util.Collections.emptyMap();
    public QuestionAdapter(OnQuestionClick listener){ this.listener=listener; }
    private List<CatalogModels.PublishedQuestionItem> allItems=List.of();
    private List<CatalogModels.PublishedQuestionItem> items=List.of();
    private String searchQuery = "";
    public void submit(List<CatalogModels.PublishedQuestionItem> v){
        allItems=v==null?List.of():new java.util.ArrayList<>(v);
        applyFilter();
    }
    public void setSearchQuery(String query) {
        searchQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        applyFilter();
    }
    private void applyFilter() {
        if (searchQuery.isEmpty()) items = new java.util.ArrayList<>(allItems);
        else {
            java.util.ArrayList<CatalogModels.PublishedQuestionItem> filtered = new java.util.ArrayList<>();
            for (CatalogModels.PublishedQuestionItem item : allItems) {
                String number = item.numberLabel() == null ? numberLabels.get(item.id()) : item.numberLabel();
                if (matches(number) || matches(item.stemPreview()) || matches(item.id())
                        || matches(item.questionType()) || matches(item.chapterCode())) filtered.add(item);
            }
            items = filtered;
        }
        notifyDataSetChanged();
    }
    private boolean matches(String value) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(searchQuery);
    }
    /** Marks rows as coming from a downloaded package (shows the Offline tag). */
    public void setOffline(boolean offline){ this.offline=offline; }
    /** Number of questions on previous pages, so numbering continues across pages. */
    public void setPageOffset(int offset){ this.pageOffset=Math.max(0,offset); }
    public void setNumberLabels(java.util.Map<String,String> labels){
        this.numberLabels = labels == null ? java.util.Collections.emptyMap() : new java.util.HashMap<>(labels);
        applyFilter();
    }

    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup p,int t){return new VH(LayoutInflater.from(p.getContext()).inflate(R.layout.item_question,p,false));}
    @Override public void onBindViewHolder(@NonNull VH h,int i){
        var x=items.get(i);
        var ctx=h.itemView.getContext();
        String originalLabel = x.numberLabel();
        if (originalLabel == null || originalLabel.isBlank()) originalLabel = numberLabels.get(x.id());
        String normalizedLabel = originalLabel == null ? "" : originalLabel.trim();
        String cleanLabel = normalizedLabel.replaceFirst("(?i)^\\s*qn\\s*[:-]\\s*", "").trim();
        h.number.setText(cleanLabel.isBlank()
                ? ctx.getString(R.string.question_n, pageOffset+i+1)
                : "Qn- " + cleanLabel);
        String preview = x.stemPreview();
        h.preview.bind(preview);
        h.type.setText(x.questionType()==null?ctx.getString(R.string.question_generic):x.questionType());
        String diff=x.difficulty();
        h.difficulty.setVisibility(diff==null||diff.isBlank()?View.GONE:View.VISIBLE);
        if(diff!=null) h.difficulty.setText(diff);
        h.marks.setVisibility(x.marks()==null?View.GONE:View.VISIBLE);
        if(x.marks()!=null) h.marks.setText(ctx.getString(R.string.marks_n, x.marks().stripTrailingZeros().toPlainString()));
        h.offlineTag.setVisibility(offline?View.VISIBLE:View.GONE);

        String source = x.sourceLabel() == null ? "" : x.sourceLabel().trim();
        String badge = source.isEmpty() ? "" : source;
        if (x.sourceYear() != null) {
            badge = badge.isEmpty() ? String.valueOf(x.sourceYear()) : badge + " " + x.sourceYear();
        }
        h.sourceBadge.setText(badge);
        h.sourceBadge.setVisibility(badge.isBlank() ? View.GONE : View.VISIBLE);

        String ch=x.chapterCode();
        h.meta.setVisibility(ch==null||ch.isBlank()?View.GONE:View.VISIBLE);
        if(ch!=null) h.meta.setText(ctx.getString(R.string.chapter_code_n, ch));
        h.id.setText(x.id());
        String d=diff==null?"":diff.toUpperCase(Locale.ROOT);
        int color = d.equals("EASY")?R.color.success : d.equals("MEDIUM")?R.color.accent : d.equals("HARD")?R.color.error : R.color.primary;
        h.strip.setBackgroundColor(ctx.getColor(color));
        h.itemView.setOnClickListener(v -> listener.onClick(x));
    }
    @Override public int getItemCount(){return items.size();}
    @Override public void onViewRecycled(@NonNull VH holder) {
        holder.preview.clear();
        super.onViewRecycled(holder);
    }
    static final class VH extends RecyclerView.ViewHolder{
        final TextView number,meta,id,type,difficulty,marks,offlineTag,sourceBadge; final QuestionPreviewView preview; final View strip;
        VH(View v){super(v);number=v.findViewById(R.id.questionNumber);preview=v.findViewById(R.id.questionPreview);meta=v.findViewById(R.id.questionMeta);id=v.findViewById(R.id.questionId);
            type=v.findViewById(R.id.questionTypeTag);difficulty=v.findViewById(R.id.questionDifficultyTag);marks=v.findViewById(R.id.questionMarksTag);
            offlineTag=v.findViewById(R.id.questionOfflineTag);sourceBadge=v.findViewById(R.id.questionSourceBadge);strip=v.findViewById(R.id.difficultyStrip);}
    }
}