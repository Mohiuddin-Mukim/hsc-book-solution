package bd.hscsolution.student.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Comparator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import bd.hscsolution.student.R;

public final class ChapterBlockAdapter extends RecyclerView.Adapter<ChapterBlockAdapter.Holder> {
    public interface Listener { void onClick(JsonObject block); }


    private static final Pattern NUMBER_PARTS = Pattern.compile("(\\d+|\\D+)");
    private static final Comparator<JsonObject> BLOCK_NATURAL_ORDER = (left, right) -> {
        String a = sortKey(left);
        String b = sortKey(right);
        int compared = naturalCompare(a, b);
        if (compared != 0) return compared;
        int orderA = intValue(left, "displayOrder");
        int orderB = intValue(right, "displayOrder");
        if (orderA != orderB) return Integer.compare(orderA, orderB);
        return text(left, "id").compareTo(text(right, "id"));
    };

    private static String sortKey(JsonObject block) {
        String number = text(block, "numberLabel").trim();
        if (number.isEmpty()) number = text(block, "title").trim();
        return number;
    }

    private static int intValue(JsonObject object, String key) {
        try { return object.has(key) ? object.get(key).getAsInt() : 0; }
        catch (Exception ignored) { return 0; }
    }

    /** Compares embedded digit runs numerically: 1.9 precedes 1.10. */
    private static int naturalCompare(String left, String right) {
        String a = left == null ? "" : left.toLowerCase(Locale.ROOT);
        String b = right == null ? "" : right.toLowerCase(Locale.ROOT);
        Matcher ma = NUMBER_PARTS.matcher(a), mb = NUMBER_PARTS.matcher(b);
        while (true) {
            boolean ha = ma.find(), hb = mb.find();
            if (!ha || !hb) {
                if (ha != hb) return ha ? 1 : -1;
                return a.compareTo(b);
            }
            String x = ma.group(), y = mb.group();
            boolean xd = Character.isDigit(x.charAt(0)), yd = Character.isDigit(y.charAt(0));
            int c;
            if (xd && yd) {
                String nx = x.replaceFirst("^0+(?!$)", "");
                String ny = y.replaceFirst("^0+(?!$)", "");
                c = Integer.compare(nx.length(), ny.length());
                if (c == 0) c = nx.compareTo(ny);
                if (c == 0) c = Integer.compare(x.length(), y.length());
            } else {
                c = x.compareTo(y);
            }
            if (c != 0) return c;
        }
    }

    private final Listener listener;
    private List<JsonObject> allBlocks = List.of();
    private List<JsonObject> blocks = List.of();
    private String searchQuery = "";

    public ChapterBlockAdapter(Listener listener) { this.listener = listener; }

    public void submit(List<JsonObject> values) {
        allBlocks = values == null ? List.of() : new ArrayList<>(values);
        allBlocks.sort(BLOCK_NATURAL_ORDER);
        applyFilter();
    }

    public void setSearchQuery(String query) {
        searchQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        applyFilter();
    }

    private void applyFilter() {
        if (searchQuery.isEmpty()) {
            blocks = new ArrayList<>(allBlocks);
        } else {
            List<JsonObject> filtered = new ArrayList<>();
            for (JsonObject block : allBlocks) if (matches(block, searchQuery)) filtered.add(block);
            blocks = filtered;
        }
        notifyDataSetChanged();
    }

    private boolean matches(JsonObject block, String query) {
        if (contains(text(block, "numberLabel"), query)
                || contains(text(block, "title"), query)
                || contains(text(block, "blockType"), query)
                || contains(text(block, "externalId"), query)) return true;
        JsonArray items = block.has("items") && block.get("items").isJsonArray()
                ? block.getAsJsonArray("items") : new JsonArray();
        return matchesItems(items, query);
    }

    private boolean matchesItems(JsonArray items, String query) {
        for (JsonElement element : items) {
            if (!element.isJsonObject()) continue;
            JsonObject item = element.getAsJsonObject();
            if (contains(text(item, "numberLabel"), query)
                    || contains(text(item, "title"), query)
                    || contains(text(item, "externalId"), query)) return true;
            if (item.has("question") && item.get("question").isJsonObject()) {
                JsonObject question = item.getAsJsonObject("question");
                if (contains(text(question, "stem"), query)
                        || contains(text(question, "numberLabel"), query)
                        || contains(text(question, "externalId"), query)
                        || contains(text(question, "id"), query)) return true;
            }
            if (item.has("children") && item.get("children").isJsonArray()
                    && matchesItems(item.getAsJsonArray("children"), query)) return true;
        }
        return false;
    }

    private boolean contains(String value, String query) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(query);
    }

    @NonNull @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_chapter_block, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        JsonObject block = blocks.get(position);
        String numberLabel = text(block, "numberLabel").trim();
        String rawTitle = text(block, "title").trim();
        String blockType = text(block, "blockType").trim();
        String typeLabel = humanizeType(blockType);

        // Fix: never concatenate numberLabel + title when title already contains it
        String displayTitle = cleanTitle(rawTitle, numberLabel, typeLabel);
        holder.title.setText(displayTitle);

        boolean showBadge = shouldShowNumberBadge(numberLabel, displayTitle);
        if (showBadge) {
            holder.number.setVisibility(View.VISIBLE);
            holder.number.setText(numberLabel);
        } else {
            holder.number.setVisibility(View.GONE);
        }

        holder.typeTag.setText(typeLabel);

        JsonArray items = block.has("items") && block.get("items").isJsonArray()
                ? block.getAsJsonArray("items") : new JsonArray();
        int count = countQuestions(items);
        holder.count.setText(count == 1 ? "1 question" : count + " questions");

        int accent = accentColor(blockType);
        holder.accent.setBackgroundColor(ContextCompat.getColor(holder.itemView.getContext(), accent));

        holder.itemView.setOnClickListener(v -> listener.onClick(block));
    }

    private String cleanTitle(String title, String numberLabel, String typeLabel) {
        if (title == null || title.isBlank()) {
            if (numberLabel != null && !numberLabel.isBlank()) return numberLabel;
            return typeLabel == null || typeLabel.isBlank() ? "Block" : typeLabel;
        }
        String t = title.trim();
        if (numberLabel != null && !numberLabel.isBlank()) {
            String n = numberLabel.trim();
            if (t.equalsIgnoreCase(n)) {
                return typeLabel != null && !typeLabel.isBlank() ? typeLabel : n;
            }
            if (t.regionMatches(true, 0, n, 0, n.length())) {
                String remainder = t.substring(n.length()).trim();
                while (!remainder.isEmpty() && ":-–—.·".indexOf(remainder.charAt(0)) >= 0) {
                    remainder = remainder.substring(1).trim();
                }
                if (!remainder.isEmpty()) return remainder;
            }
        }
        return t;
    }

    /** Badge only for compact labels; hide when title already starts with the label. */
    private boolean shouldShowNumberBadge(String numberLabel, String displayTitle) {
        if (numberLabel == null || numberLabel.isBlank()) return false;
        String n = numberLabel.trim();
        if (n.length() > 24) return false;
        if (displayTitle != null) {
            String d = displayTitle.trim();
            if (d.equalsIgnoreCase(n)) return false;
            if (d.regionMatches(true, 0, n, 0, n.length())) {
                int next = n.length();
                if (next >= d.length()) return false;
                char c = d.charAt(next);
                if (c == ' ' || c == ':' || c == '-' || c == '–' || c == '—' || c == '.') return false;
            }
        }
        return true;
    }

    private String humanizeType(String blockType) {
        if (blockType == null || blockType.isBlank()) return "Block";
        return switch (blockType.trim().toUpperCase(Locale.ROOT)) {
            case "STUDENTS_WORK" -> "Students' Work";
            case "WORKED_EXAMPLE" -> "Worked Example";
            case "THEORY_MCQ" -> "Theory MCQ";
            case "EXERCISE" -> "Exercise";
            case "QUESTION_GROUP" -> "Question Group";
            case "TOPIC_GROUP" -> "Topic Group";
            case "INSTRUCTION" -> "Instruction";
            case "PASSAGE" -> "Passage";
            case "CUSTOM" -> "Section";
            default -> blockType.replace('_', ' ');
        };
    }

    private int accentColor(String blockType) {
        if (blockType == null) return R.color.primary;
        return switch (blockType.trim().toUpperCase(Locale.ROOT)) {
            case "STUDENTS_WORK" -> R.color.primary;
            case "WORKED_EXAMPLE" -> R.color.secondary;
            case "EXERCISE" -> R.color.accent;
            case "THEORY_MCQ" -> R.color.primary_dark;
            default -> R.color.primary;
        };
    }

    private int countQuestions(JsonArray items) {
        int count = 0;
        for (JsonElement element : items) {
            if (!element.isJsonObject()) continue;
            JsonObject item = element.getAsJsonObject();
            if ("QUESTION".equals(text(item, "nodeType"))
                    && item.has("question")
                    && item.get("question").isJsonObject()) {
                count++;
            }
            if (item.has("children") && item.get("children").isJsonArray()) {
                count += countQuestions(item.getAsJsonArray("children"));
            }
        }
        return count;
    }

    private static String text(JsonObject object, String key) {
        return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : "";
    }

    @Override public int getItemCount() { return blocks.size(); }

    static final class Holder extends RecyclerView.ViewHolder {
        final View accent;
        final TextView number, title, typeTag, count;
        final ImageView chevron;

        Holder(View view) {
            super(view);
            accent = view.findViewById(R.id.blockAccent);
            number = view.findViewById(R.id.blockNumber);
            title = view.findViewById(R.id.blockTitle);
            typeTag = view.findViewById(R.id.blockTypeTag);
            count = view.findViewById(R.id.blockCount);
            chevron = view.findViewById(R.id.blockChevron);
        }
    }
}