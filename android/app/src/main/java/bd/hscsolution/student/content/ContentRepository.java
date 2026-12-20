package bd.hscsolution.student.content;

import bd.hscsolution.student.network.ApiClient;
import bd.hscsolution.student.network.ApiErrorMapper;
import bd.hscsolution.student.AppDatabase;
import bd.hscsolution.student.offline.OfflineContentEntity;
import bd.hscsolution.student.offline.OfflineManifestEntity;
import bd.hscsolution.student.offline.OfflineResourceEntity;
import bd.hscsolution.student.offline.OfflineManager;
import bd.hscsolution.student.offline.OfflineModels;
import com.google.gson.Gson;
import retrofit2.Response;

public final class ContentRepository {
    private final ContentApi api;
    private final AppDatabase database;
    private final bd.hscsolution.student.auth.AuthManager authManager;
    private final android.content.Context appContext;
    private final Gson gson = new Gson();

    public ContentRepository(android.content.Context context, ApiClient client, AppDatabase database,
                             bd.hscsolution.student.auth.AuthManager authManager) {
        this.appContext = context.getApplicationContext();
        this.api = client.contentApi();
        this.database = database;
        this.authManager = authManager;
    }

    public CatalogModels.PageResponse<CatalogModels.SubjectItem> subjects(int page, int size) throws Exception {
        String key = "subjects:" + page + ":" + size;
        return cachedPage(key, new com.google.gson.reflect.TypeToken<CatalogModels.PageResponse<CatalogModels.SubjectItem>>(){}.getType(),
                () -> api.subjects(page, size).execute());
    }

    public CatalogModels.PageResponse<CatalogModels.PaperItem> papers(String subjectId, int page, int size) throws Exception {
        String key = "papers:" + subjectId + ":" + page + ":" + size;
        return cachedPage(key, new com.google.gson.reflect.TypeToken<CatalogModels.PageResponse<CatalogModels.PaperItem>>(){}.getType(),
                () -> api.papers(subjectId, page, size).execute());
    }

    public CatalogModels.PageResponse<CatalogModels.BookItem> books(String subjectId, int page, int size) throws Exception { return books(subjectId, null, page, size); }

    public CatalogModels.PageResponse<CatalogModels.BookItem> books(String subjectId, String paperId, int page, int size) throws Exception {
        String key = "books:" + subjectId + ":" + (paperId == null ? "all" : paperId) + ":" + page + ":" + size;
        return cachedPage(key, new com.google.gson.reflect.TypeToken<CatalogModels.PageResponse<CatalogModels.BookItem>>(){}.getType(),
                () -> api.books(subjectId, page, size, paperId).execute());
    }

    public CatalogModels.PageResponse<CatalogModels.EditionItem> editions(String bookId, int page, int size) throws Exception {
        String key = "editions:" + bookId + ":" + page + ":" + size;
        return cachedPage(key, new com.google.gson.reflect.TypeToken<CatalogModels.PageResponse<CatalogModels.EditionItem>>(){}.getType(),
                () -> api.editions(bookId, page, size).execute());
    }

    public CatalogModels.PageResponse<CatalogModels.ChapterItem> chapters(String paperId, int page, int size) throws Exception {
        String key = "chapters:" + paperId + ":" + page + ":" + size;
        return cachedPage(key, new com.google.gson.reflect.TypeToken<CatalogModels.PageResponse<CatalogModels.ChapterItem>>(){}.getType(),
                () -> api.chapters(paperId, page, size).execute());
    }

    public com.google.gson.JsonObject chapterContent(String chapterId, String language) throws Exception {
        String key = "chapter-content:" + chapterId + ":" + (language == null ? "bn" : language.toLowerCase(java.util.Locale.ROOT));
        try {
            Response<com.google.gson.JsonObject> r = api.chapterContent(chapterId, language).execute();
            if (!r.isSuccessful()) throw ApiErrorMapper.from(r);
            com.google.gson.JsonObject live = requireBody(r.body());
            com.google.gson.JsonObject safe = sanitizeChapterIndex(live);
            saveCatalogCache(key, safe);
            return live;
        } catch (Exception networkOrApiError) {
            if (!mayUseStaleCatalog(networkOrApiError)) throw networkOrApiError;
            bd.hscsolution.student.cache.CatalogCacheEntity cached = database.catalogCacheDao().find(key);
            if (cached != null && cached.json != null && !cached.json.isBlank())
                return com.google.gson.JsonParser.parseString(cached.json).getAsJsonObject();
            if (!isNetworkConnected()) throw new java.io.IOException(
                    "Your content is not downloaded yet. Please turn on internet and download it for offline access.");
            throw networkOrApiError;
        }
    }

    private boolean isNetworkConnected() {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) appContext.getSystemService(android.content.Context.CONNECTIVITY_SERVICE);
            android.net.Network network = cm == null ? null : cm.getActiveNetwork();
            android.net.NetworkCapabilities caps = network == null ? null : cm.getNetworkCapabilities(network);
            return caps != null && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (Exception ignored) { return false; }
    }

    public CatalogModels.PageResponse<CatalogModels.PublishedQuestionItem> questions(
            String chapterId, String type, String difficulty, String minMarks, String maxMarks,
            int page, int size) throws Exception {
        String key = "questions:" + chapterId + ":" + type + ":" + difficulty + ":" + minMarks + ":" + maxMarks + ":" + page + ":" + size;
        java.lang.reflect.Type typeToken = new com.google.gson.reflect.TypeToken<CatalogModels.PageResponse<CatalogModels.PublishedQuestionItem>>(){}.getType();
        try {
            Response<CatalogModels.PageResponse<CatalogModels.PublishedQuestionItem>> response =
                    api.questions(chapterId, type, difficulty, minMarks, maxMarks, page, size).execute();
            if (!response.isSuccessful()) throw ApiErrorMapper.from(response);
            CatalogModels.PageResponse<CatalogModels.PublishedQuestionItem> body = requireBody(response.body());
            com.google.gson.JsonObject index = gson.toJsonTree(body).getAsJsonObject();
            if (index.has("items") && index.get("items").isJsonArray()) {
                for (com.google.gson.JsonElement item : index.getAsJsonArray("items")) {
                    if (!item.isJsonObject()) continue;
                    com.google.gson.JsonObject row = item.getAsJsonObject();
                    row.remove("stem"); row.remove("statement"); row.remove("solution");
                    row.remove("answer"); row.remove("hints"); row.remove("media"); row.remove("attachments");
                }
            }
            saveCatalogCache(key, index);
            return body;
        } catch (Exception networkOrApiError) {
            if (!mayUseStaleCatalog(networkOrApiError)) throw networkOrApiError;
            bd.hscsolution.student.cache.CatalogCacheEntity cached = database.catalogCacheDao().find(key);
            if (cached != null && cached.json != null && !cached.json.isBlank())
                return gson.fromJson(cached.json, typeToken);
            throw networkOrApiError;
        }
    }

    public CatalogModels.QuestionDetail question(String id, String language) throws Exception {
        try {
            Response<CatalogModels.QuestionDetail> r = api.question(id, language).execute();
            if (!r.isSuccessful()) throw ApiErrorMapper.from(r);
            return requireBody(r.body());
        } catch (Exception networkOrApiError) {
            boolean expiredLocalCopy = false;
            boolean unverifiedLocalCopy = false;
            for (OfflineManifestEntity manifest : OfflineManager.uniqueCompleteManifests(database)) {
                if (OfflineManager.isAccessExpired(manifest) || OfflineManager.isAccessUnverified(manifest, authManager.currentUserId())) {
                    for (OfflineResourceEntity resource : database.offlineResourceDao().byManifest(manifest.manifestId)) {
                        if ("QUESTION".equals(resource.resourceType) && id.equals(resource.resourceId)) {
                            if (OfflineManager.isAccessExpired(manifest)) expiredLocalCopy = true;
                            else unverifiedLocalCopy = true;
                        }
                    }
                    continue;
                }
                for (OfflineResourceEntity resource : database.offlineResourceDao().byManifest(manifest.manifestId)) {
                    if (!"QUESTION".equals(resource.resourceType) || !resource.complete
                            || !id.equals(resource.resourceId)) continue;
                    OfflineContentEntity local = database.offlineContentDao().find(
                            id, language, resource.resourceVersion);
                    if (local == null || local.json == null || local.json.isBlank()) continue;
                    if (!OfflineManager.isManifestIntact(database, manifest.manifestId)) continue;
                    return gson.fromJson(local.json, CatalogModels.QuestionDetail.class);
                }
            }
            if (expiredLocalCopy) throw new java.io.IOException(
                    "Your offline access for this chapter has expired. If you believe this is incorrect, contact support through Profile → Help & Support.");
            if (unverifiedLocalCopy) throw new java.io.IOException(
                    "This offline package is not verified for the signed-in account or has no verified expiry. Connect to the internet and refresh access before opening it.");
            if (!isNetworkConnected()) throw new java.io.IOException(
                    "Your content is not downloaded yet. Please turn on internet and download it for offline access.");
            throw networkOrApiError;
        }
    }

    public CatalogModels.PageResponse<CatalogModels.PublishedQuestionItem> offlineQuestionsForManifest(
            String manifestId, String language, int page, int size,
            String type, String difficulty, String minMarks, String maxMarks) throws Exception {
        OfflineManifestEntity manifest = database.offlineManifestDao().find(manifestId);
        if (manifest == null || !manifest.complete
                || !OfflineManager.isManifestIntact(database, manifestId)) {
            throw new java.io.IOException("This offline package is incomplete or a local file is missing/corrupt. Please download it again.");
        }
        if (OfflineManager.isAccessExpired(manifest)) {
            throw new java.io.IOException("Your offline access has expired. If you believe this is incorrect, contact support through Profile → Help & Support.");
        }
        if (OfflineManager.isAccessUnverified(manifest, authManager.currentUserId())) {
            throw new java.io.IOException("This offline package is not verified for the signed-in account or has no verified expiry. Connect to the internet and refresh access before opening it.");
        }
        java.util.List<CatalogModels.PublishedQuestionItem> items = new java.util.ArrayList<>();
        for (OfflineResourceEntity resource : database.offlineResourceDao().byManifest(manifestId)) {
            if (!"QUESTION".equals(resource.resourceType) || !resource.complete) continue;
            OfflineContentEntity local = database.offlineContentDao().find(resource.resourceId, language, resource.resourceVersion);
            if (local == null || local.json == null || local.json.isBlank()) continue;
            CatalogModels.QuestionDetail detail = gson.fromJson(local.json, CatalogModels.QuestionDetail.class);
            if (detail == null || detail.version() == null) continue;
            if (type != null && !type.isBlank() && !type.equalsIgnoreCase(detail.questionType())) continue;
            if (difficulty != null && !difficulty.isBlank() && !difficulty.equalsIgnoreCase(detail.difficulty())) continue;
            java.math.BigDecimal marks = detail.version().marks();
            if (minMarks != null && !minMarks.isBlank()
                    && (marks == null || marks.compareTo(new java.math.BigDecimal(minMarks)) < 0)) continue;
            if (maxMarks != null && !maxMarks.isBlank()
                    && (marks == null || marks.compareTo(new java.math.BigDecimal(maxMarks)) > 0)) continue;
            items.add(new CatalogModels.PublishedQuestionItem(
                    detail.id(), detail.chapterId(), detail.chapterCode(), detail.questionType(),
                    detail.difficulty(), marks, detail.version().id(), null, null));
        }
        items.sort(java.util.Comparator.comparing(CatalogModels.PublishedQuestionItem::id));
        int safeSize = Math.max(1, size);
        int total = items.size();
        int from = Math.min(Math.max(0, page) * safeSize, total);
        int to = Math.min(from + safeSize, total);
        int pages = total == 0 ? 0 : (int) Math.ceil(total / (double) safeSize);
        return new CatalogModels.PageResponse<>(new java.util.ArrayList<>(items.subList(from, to)),
                Math.max(0, page), safeSize, total, pages);
    }

    public OfflineModels.ManifestResponse offlineChapterManifest(String chapterId, String language) throws Exception {
        Response<OfflineModels.ManifestResponse> r = api.offlineChapter(chapterId, language).execute();
        if (!r.isSuccessful()) throw ApiErrorMapper.from(r);
        return requireBody(r.body());
    }

    public OfflineModels.ManifestResponse offlineBookManifest(String bookId, String language) throws Exception {
        Response<OfflineModels.ManifestResponse> r = api.offlineBook(bookId, language).execute();
        if (!r.isSuccessful()) throw ApiErrorMapper.from(r);
        return requireBody(r.body());
    }


    public CatalogModels.SearchPageResponse search(
            String query, String subjectId, String paperId, String chapterId,
            String language, String type, String difficulty, int page, int size) throws Exception {
        Response<CatalogModels.SearchPageResponse> r = api.search(
                query, subjectId, paperId, chapterId, language, type, difficulty, page, size).execute();
        if (!r.isSuccessful()) throw ApiErrorMapper.from(r);
        return requireBody(r.body());
    }

    public java.util.List<BookmarkModels.BookmarkItem> bookmarksDetailed(String q,String type,String tag)throws Exception{Response<java.util.List<BookmarkModels.BookmarkItem>> r=api.bookmarksDetailed(q==null||q.isBlank()?null:q.trim(),"All".equals(type)?null:type,tag==null||tag.isBlank()?null:tag.trim()).execute();if(!r.isSuccessful())throw ApiErrorMapper.from(r);return r.body()==null?java.util.List.of():r.body();}
    public BookmarkModels.BookmarkItem updateBookmarkNote(String id,String note)throws Exception{Response<BookmarkModels.BookmarkItem> r=api.updateBookmarkNote(id,java.util.Map.of("note",note==null?"":note)).execute();if(!r.isSuccessful())throw ApiErrorMapper.from(r);return r.body();}

    public BookmarkModels.BookmarkResponse bookmark(String questionId) throws Exception {
        Response<BookmarkModels.BookmarkResponse> r = api.bookmark(questionId).execute();
        if (!r.isSuccessful()) throw ApiErrorMapper.from(r);
        return requireBody(r.body());
    }

    public BookmarkModels.BookmarkResponse addBookmark(String questionId) throws Exception {
        return addBookmark(questionId, null);
    }
    public BookmarkModels.BookmarkResponse addBookmark(String questionId, String note) throws Exception {
        Response<BookmarkModels.BookmarkResponse> r = api.addBookmark(questionId, java.util.Map.of("note", note == null ? "" : note)).execute();
        if (!r.isSuccessful()) throw ApiErrorMapper.from(r);
        return requireBody(r.body());
    }

    public BookmarkModels.BookmarkResponse removeBookmark(String questionId) throws Exception {
        Response<BookmarkModels.BookmarkResponse> r = api.removeBookmark(questionId).execute();
        if (!r.isSuccessful()) throw ApiErrorMapper.from(r);
        return requireBody(r.body());
    }

    private boolean mayUseStaleCatalog(Exception error) {
        if (error instanceof bd.hscsolution.student.network.ApiException apiError) {
            int code = apiError.error() == null ? 0 : apiError.error().httpCode();
            return code != 401 && code != 403 && code != 404;
        }
        return true;
    }

    private interface PageCall<T> { Response<T> execute() throws Exception; }

    private <T> T cachedPage(String key, java.lang.reflect.Type type, PageCall<T> call) throws Exception {
        try {
            Response<T> response = call.execute();
            if (!response.isSuccessful()) throw ApiErrorMapper.from(response);
            T body = requireBody(response.body());
            saveCatalogCache(key, gson.toJsonTree(body).getAsJsonObject());
            return body;
        } catch (Exception networkOrApiError) {
            if (!mayUseStaleCatalog(networkOrApiError)) throw networkOrApiError;
            bd.hscsolution.student.cache.CatalogCacheEntity cached = database.catalogCacheDao().find(key);
            if (cached != null && cached.json != null && !cached.json.isBlank())
                return gson.fromJson(cached.json, type);
            throw networkOrApiError;
        }
    }

    private void saveCatalogCache(String key, com.google.gson.JsonObject value) {
        bd.hscsolution.student.cache.CatalogCacheEntity row = new bd.hscsolution.student.cache.CatalogCacheEntity();
        row.cacheKey = key;
        row.json = value.toString();
        row.fetchedAtEpochMs = System.currentTimeMillis();
        row.serverVersion = value.has("version") && !value.get("version").isJsonNull() ? value.get("version").getAsString() : null;
        database.catalogCacheDao().upsert(row);
    }

    /** Keep block/question navigation metadata, but strip detail text, solutions and media. */
    private com.google.gson.JsonObject sanitizeChapterIndex(com.google.gson.JsonObject source) {
        com.google.gson.JsonObject copy = source.deepCopy();
        if (copy.has("blocks") && copy.get("blocks").isJsonArray()) {
            com.google.gson.JsonArray safe = new com.google.gson.JsonArray();
            for (com.google.gson.JsonElement item : copy.getAsJsonArray("blocks")) {
                if (item != null && item.isJsonObject()) safe.add(sanitizeBlock(item.getAsJsonObject()));
            }
            copy.add("blocks", safe);
        }
        return copy;
    }

    private com.google.gson.JsonObject sanitizeBlock(com.google.gson.JsonObject source) {
        com.google.gson.JsonObject out = new com.google.gson.JsonObject();
        for (java.util.Map.Entry<String,com.google.gson.JsonElement> e : source.entrySet()) {
            String k = e.getKey().toLowerCase(java.util.Locale.ROOT);
            if (java.util.Set.of("stem","statement","solution","answer","hint","hints","steps","explanation",
                    "options","attachments","media","mediaitems","content","body","questiontext").contains(k)) continue;
            if ("question".equals(k) && e.getValue().isJsonObject()) {
                com.google.gson.JsonObject q = e.getValue().getAsJsonObject();
                com.google.gson.JsonObject qIndex = new com.google.gson.JsonObject();
                for (String field : java.util.List.of("id","chapterId","chapterCode","questionType","difficulty",
                        "marks","publishedVersionId","sourceLabel","sourceYear","examBoard","sourceTag")) {
                    if (q.has(field)) qIndex.add(field, q.get(field).deepCopy());
                }
                out.add(e.getKey(), qIndex);
            } else if ("children".equals(k) && e.getValue().isJsonArray()) {
                com.google.gson.JsonArray children = new com.google.gson.JsonArray();
                for (com.google.gson.JsonElement child : e.getValue().getAsJsonArray())
                    if (child.isJsonObject()) children.add(sanitizeBlock(child.getAsJsonObject()));
                out.add(e.getKey(), children);
            } else if (e.getValue().isJsonPrimitive() || e.getValue().isJsonNull()) {
                out.add(e.getKey(), e.getValue().deepCopy());
            } else if (e.getValue().isJsonArray() && !"items".equals(k)) {
                out.add(e.getKey(), e.getValue().deepCopy());
            } else if ("items".equals(k) && e.getValue().isJsonArray()) {
                com.google.gson.JsonArray children = new com.google.gson.JsonArray();
                for (com.google.gson.JsonElement child : e.getValue().getAsJsonArray())
                    if (child.isJsonObject()) children.add(sanitizeBlock(child.getAsJsonObject()));
                out.add(e.getKey(), children);
            }
        }
        return out;
    }

    private static <T> T requireBody(T body) throws java.io.IOException {
        if (body == null) throw new java.io.IOException("Could not load content. The server returned an empty response.");
        return body;
    }
}
