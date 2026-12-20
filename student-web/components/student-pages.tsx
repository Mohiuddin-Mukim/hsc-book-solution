"use client";
import Link from "next/link";
import { useEffect, useMemo, useRef, useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import {
  useMutation,
  useQueries,
  useQuery,
  useQueryClient,
} from "@tanstack/react-query";
import { api, getErrorMessage, pageItems, qs, ApiError } from "@/lib/api";
import type {
  Page,
  Subject,
  Paper,
  Book,
  Chapter,
  Plan,
  Bookmark,
  Block,
  ContentItem,
  QuestionDetail,
} from "@/lib/types";
import type {
  Profile,
  SearchResult,
  ManualPortalCreate,
  PaymentStatus,
  Transaction,
  Device,
} from "@/lib/contracts";
import { useAppStore } from "@/store/app-store";
import { MobileNav } from "./mobile-nav";
import { trackWebEvent } from "./analytics-tracker";
import { AuthGuard } from "./auth-guard";
import { EmptyState } from "./empty-state";
import { Alert } from "./alert";
import { MathContent } from "./math-content";
import { PlanCard } from "./plan-card";
import { ProfileAvatar } from "./profile-avatar";
import { MediaImage } from "./media-image";
import {
  BookOpen,
  ChevronRight,
  Bookmark as BookmarkIcon,
  BookmarkCheck,
  Lock,
  ArrowLeft,
  ArrowRight,
  Search,
  Trash2,
  Save,
  ShieldCheck,
  Smartphone,
} from "lucide-react";

type BookEdition = {
  id: string;
  editionLabel: string;
  publicationYear?: number | string | null;
};

type ChapterContentResponse = {
  chapter?: {
    title?: string;
    subjectName?: string;
    paperName?: string;
    code?: string;
  };
  blocks?: Block[];
};

function PageTitle({
  title,
  sub,
  back,
}: {
  title: string;
  sub?: string;
  back?: string;
}) {
  return (
    <div className="page-title">
      {back && (
        <Link href={back} className="back-link">
          <ArrowLeft size={17} />
        </Link>
      )}
      <div>
        <h1>{title}</h1>
        {sub && <p>{sub}</p>}
      </div>
    </div>
  );
}

function Guard({ children }: { children: React.ReactNode }) {
  return (
    <AuthGuard>
      <div className="container page-pad">{children}</div>
      <MobileNav />
    </AuthGuard>
  );
}

function ErrorBox({ error }: { error: unknown }) {
  return (
    <Alert
      message={getErrorMessage(
        error,
        "কনটেন্ট লোড করা যায়নি। আবার চেষ্টা করুন।",
      )}
    />
  );
}

export function DashboardPage() {
  const bn = useAppStore((s) => s.language === "bn");
  const [lastRead, setLastRead] = useState<{
    id: string;
    title: string;
    at: number;
  } | null>(null);
  useEffect(() => {
    try {
      const v = localStorage.getItem("hsc_last_read");
      if (v) setLastRead(JSON.parse(v));
    } catch {}
  }, []);
  const profile = useQuery({
    queryKey: ["profile"],
    queryFn: () => api<Profile>("/student/profile"),
  });
  const plans = useQuery({
    queryKey: ["student-plans"],
    queryFn: () => api<Plan[]>("/student/plans"),
  });
  const marks = useQuery({
    queryKey: ["bookmarks", "dashboard"],
    queryFn: () => api<Bookmark[]>("/student/bookmarks/detailed?q=&tag=&type="),
  });
  const subjects = useQuery({
    queryKey: ["subjects"],
    queryFn: () => api<Page<Subject>>("/catalog/subjects?page=0&size=100"),
  });
  return (
    <Guard>
      <div className="dashboard-welcome">
        <div>
          <span className="eyebrow">
            {bn ? "আপনার পড়াশোনার জায়গা" : "YOUR LEARNING SPACE"}
          </span>
          <h1>
            {bn ? "স্বাগতম, " : "Welcome back, "}
            {profile.data?.displayName || ""}
          </h1>
          <p>
            {bn
              ? "আজ একটু একটু করে এগিয়ে যান।"
              : "A little progress today goes a long way."}
          </p>
        </div>
        <Link href="/library" className="btn btn-primary">
          {bn ? "লাইব্রেরি খুলুন" : "Open library"} <ArrowRight size={17} />
        </Link>
      </div>
      {lastRead && (
        <Link href={`/reader/${lastRead.id}`} className="continue-card">
          <span className="catalog-icon">
            <BookOpen />
          </span>
          <div>
            <small>{bn ? "যেখানে শেষ করেছিলেন" : "CONTINUE READING"}</small>
            <b>
              {lastRead.title ||
                (bn ? "সর্বশেষ পড়া প্রশ্ন" : "Your last opened question")}
            </b>
          </div>
          <ArrowRight />
        </Link>
      )}
      <div className="dashboard-grid">
        <section className="panel plan-status">
          <div className="panel-heading">
            <h2>{bn ? "আপনার অ্যাক্সেস" : "Your access"}</h2>
            <span className="status-pill">
              {plans.data?.some((p) => p.accessStatus === "ACTIVE")
                ? "ACTIVE"
                : bn
                  ? "নমুনা কনটেন্ট"
                  : "Sample access"}
            </span>
          </div>
          {plans.data?.filter((p) => p.accessStatus === "ACTIVE").length ? (
            <div>
              {plans.data
                .filter((p) => p.accessStatus === "ACTIVE")
                .map((p) => (
                  <div className="active-plan" key={p.id}>
                    <b>{p.name}</b>
                    <small>
                      {bn ? "মেয়াদ শেষ হবে" : "Expires"}:{" "}
                      {p.expiresAt
                        ? new Date(p.expiresAt).toLocaleDateString()
                        : p.durationDays + " days"}
                    </small>
                  </div>
                ))}
            </div>
          ) : (
            <>
              <p>
                {bn
                  ? "আপনার প্রয়োজন অনুযায়ী প্ল্যান বেছে নিয়ে সম্পূর্ণ কনটেন্টে প্রবেশ করুন।"
                  : "Choose a plan to unlock full books and chapters."}
              </p>
              <Link href="/plans" className="text-link">
                {bn ? "প্ল্যান দেখুন" : "Explore plans"}{" "}
                <ArrowRight size={16} />
              </Link>
            </>
          )}
        </section>
        <section className="panel">
          <div className="panel-heading">
            <h2>{bn ? "নির্বাচিত বিষয়" : "Explore subjects"}</h2>
            <Link href="/library" className="text-link">
              {bn ? "সব দেখুন" : "View all"}
            </Link>
          </div>
          <div className="subject-mini-grid">
            {pageItems<Subject>(subjects.data || [])
              .slice(0, 4)
              .map((s) => (
                <Link
                  key={s.id}
                  href={`/library/${s.id}/papers`}
                  className="subject-mini"
                >
                  <BookOpen size={19} />
                  <span>{s.name}</span>
                </Link>
              ))}
          </div>
        </section>
        <section className="panel wide-panel">
          <div className="panel-heading">
            <h2>{bn ? "সাম্প্রতিক বুকমার্ক" : "Recent bookmarks"}</h2>
            <Link href="/bookmarks" className="text-link">
              {bn ? "সব বুকমার্ক" : "All bookmarks"}
            </Link>
          </div>
          {marks.data?.length ? (
            <div className="compact-list">
              {marks.data.slice(0, 4).map((b) => (
                <Link
                  key={b.bookmarkId}
                  href={`/reader/${b.questionId}`}
                  className="compact-row"
                >
                  <BookmarkIcon size={17} />
                  <div>
                    <b>{bn ? "সংরক্ষিত প্রশ্ন" : "Saved question"}</b>
                    <small>
                      {b.subject} · {b.chapter}
                    </small>
                  </div>
                  <ChevronRight size={16} />
                </Link>
              ))}
            </div>
          ) : (
            <p className="muted">
              {bn
                ? "গুরুত্বপূর্ণ প্রশ্ন বুকমার্ক করলে এখানে পাবেন।"
                : "Your saved questions will appear here."}
            </p>
          )}
        </section>
      </div>
      <section className="offline-callout">
        <div>
          <span className="eyebrow">ANDROID APP</span>
          <h2>
            {bn
              ? "অফলাইনে পড়তে Android অ্যাপ ব্যবহার করুন"
              : "Take your learning offline with Android"}
          </h2>
          <p>
            {bn
              ? "ওয়েবসাইট অনলাইন-অনলি। অফলাইনে পড়ার জন্য Android অ্যাপ ডাউনলোড করুন।"
              : "The web platform is online-only. Download chapters in the Android app for offline reading."}
          </p>
        </div>
        <a
          href={process.env.NEXT_PUBLIC_PLAY_STORE_URL || "#"}
          className="btn btn-primary"
        >
          {bn ? "অ্যাপ ডাউনলোড" : "Download app"}
        </a>
      </section>
    </Guard>
  );
}

export function LibraryPage() {
  const bn = useAppStore((s) => s.language === "bn");
  const q = useQuery({
    queryKey: ["subjects"],
    queryFn: () => api<Page<Subject>>("/catalog/subjects?page=0&size=100"),
  });
  return (
    <Guard>
      <PageTitle
        title={bn ? "বিষয় লাইব্রেরি" : "Subject library"}
        sub={
          bn
            ? "আপনার বিষয় নির্বাচন করুন।"
            : "Choose a subject to browse papers and books."
        }
      />
      {q.isError ? (
        <ErrorBox error={q.error} />
      ) : q.isLoading ? (
        <SkeletonGrid />
      ) : pageItems<Subject>(q.data).length ? (
        <div className="catalog-grid">
          {pageItems<Subject>(q.data).map((s) => (
            <Link
              className="catalog-card"
              key={s.id}
              href={`/library/${s.id}/papers`}
            >
              <span className="catalog-icon">
                <BookOpen />
              </span>
              <div>
                <small>{s.code}</small>
                <h3>{s.name}</h3>
              </div>
              <ChevronRight />
            </Link>
          ))}
        </div>
      ) : (
        <EmptyState
          title={bn ? "কোনো বিষয় পাওয়া যায়নি" : "No subjects available"}
        />
      )}
    </Guard>
  );
}

export function PapersPage({ subjectId }: { subjectId: string }) {
  const bn = useAppStore((s) => s.language === "bn");
  const subjects = useQuery({
    queryKey: ["subjects"],
    queryFn: () => api<Page<Subject>>("/catalog/subjects?page=0&size=100"),
  });
  const subject = pageItems<Subject>(subjects.data || []).find(
    (s) => s.id === subjectId,
  );
  const q = useQuery({
    queryKey: ["papers", subjectId],
    queryFn: () =>
      api<Page<Paper>>(`/catalog/subjects/${subjectId}/papers?page=0&size=100`),
  });
  return (
    <Guard>
      <PageTitle
        title={subject?.name || (bn ? "পেপার নির্বাচন" : "Choose a paper")}
        back="/library"
      />
      {q.isLoading ? (
        <SkeletonGrid />
      ) : q.isError ? (
        <ErrorBox error={q.error} />
      ) : (
        <div className="catalog-grid">
          {pageItems<Paper>(q.data).map((p) => (
            <Link
              key={p.id}
              href={`/library/${subjectId}/papers/${p.id}/books`}
              className="catalog-card"
            >
              <span className="catalog-icon">
                <BookOpen />
              </span>
              <div>
                <small>{p.code}</small>
                <h3>{p.name}</h3>
              </div>
              <ChevronRight />
            </Link>
          ))}
        </div>
      )}
    </Guard>
  );
}

export function BooksPage({
  subjectId,
  paperId,
}: {
  subjectId: string;
  paperId: string;
}) {
  const bn = useAppStore((s) => s.language === "bn");
  const q = useQuery({
    queryKey: ["books", subjectId, paperId],
    queryFn: () =>
      api<Page<Book>>(
        `/catalog/subjects/${subjectId}/books?paperId=${paperId}&page=0&size=100`,
      ),
  });
  return (
    <Guard>
      <PageTitle
        title={bn ? "বই ও সংস্করণ" : "Books & editions"}
        back={`/library/${subjectId}/papers`}
      />
      {q.isLoading ? (
        <SkeletonGrid />
      ) : q.isError ? (
        <ErrorBox error={q.error} />
      ) : (
        <div className="catalog-grid">
          {pageItems<Book>(q.data).map((b) => (
            <Link
              key={b.id}
              href={`/library/${subjectId}/papers/${paperId}/books/${b.id}`}
              className="catalog-card"
            >
              <span className="catalog-icon">
                <BookOpen />
              </span>
              <div>
                <small>{b.publisher || "HSC Academic"}</small>
                <h3>{bn ? b.titleBn || b.title : b.titleEn || b.title}</h3>
              </div>
              <ChevronRight />
            </Link>
          ))}
        </div>
      )}
    </Guard>
  );
}

export function BookDetailPage({
  subjectId,
  paperId,
  bookId,
}: {
  subjectId: string;
  paperId: string;
  bookId: string;
}) {
  const bn = useAppStore((s) => s.language === "bn");
  const editions = useQuery({
    queryKey: ["editions", bookId],
    queryFn: () =>
      api<Page<BookEdition>>(
        `/catalog/books/${bookId}/editions?page=0&size=100`,
      ),
  });
  const chapters = useQuery({
    queryKey: ["chapters", paperId],
    queryFn: () =>
      api<Page<Chapter>>(`/catalog/papers/${paperId}/chapters?page=0&size=100`),
  });
  const editionItems = pageItems<BookEdition>(editions.data);
  const chapterItems = pageItems<Chapter>(chapters.data);

  return (
    <Guard>
      <PageTitle
        title={bn ? "বইয়ের সংস্করণ ও অধ্যায়" : "Editions & chapters"}
        back={`/library/${subjectId}/papers/${paperId}/books`}
      />
      <section className="panel section-panel">
        <h2>{bn ? "সংস্করণ" : "Editions"}</h2>
        <div className="edition-row">
          {editionItems.map((e) => (
            <span key={e.id} className="tag">
              {e.editionLabel} {e.publicationYear && `· ${e.publicationYear}`}
            </span>
          ))}
          {editionItems.length === 0 && (
            <span className="muted">
              {bn ? "নির্দিষ্ট সংস্করণ নেই" : "No edition metadata"}
            </span>
          )}
        </div>
      </section>
      <div className="panel section-panel">
        <div className="panel-heading">
          <h2>{bn ? "অধ্যায়সমূহ" : "Chapters"}</h2>
          <span className="muted">
            {chapterItems.length} {bn ? "টি অধ্যায়" : "chapters"}
          </span>
        </div>
        {chapters.isLoading ? (
          <SkeletonGrid />
        ) : chapters.isError ? (
          <ErrorBox error={chapters.error} />
        ) : (
          chapterItems.map((c, i) => (
            <Link
              className="chapter-row"
              key={c.id}
              href={`/library/${subjectId}/papers/${paperId}/books/${bookId}/chapters/${c.id}`}
            >
              <span className="chapter-num">
                {String(i + 1).padStart(2, "0")}
              </span>
              <div>
                <b>{bn ? c.titleBn || c.title : c.titleEn || c.title}</b>
                <small>{c.code}</small>
              </div>
              <ChevronRight />
            </Link>
          ))
        )}
      </div>
    </Guard>
  );
}

export function ChapterPage({ chapterId }: { chapterId: string }) {
  const bn = useAppStore((s) => s.language === "bn");
  const lang = useAppStore((s) => s.language);
  const q = useQuery({
    queryKey: ["chapter-content", chapterId, lang],
    queryFn: () =>
      api<ChapterContentResponse>(
        `/catalog/chapters/${chapterId}/content?language=${lang}`,
      ),
  });
  const blocks: Block[] = useMemo(() => q.data?.blocks || [], [q.data?.blocks]);
  useEffect(() => {
    if (q.isSuccess) {
      blocks.forEach((block) =>
        trackWebEvent("BLOCK_VIEW", {
          featureKey: "content.block",
          chapterId,
          blockId: block.id,
          screenName: "/chapters/" + chapterId,
        }),
      );
    }
  }, [q.isSuccess, chapterId, blocks]);
  const locked =
    q.error instanceof ApiError &&
    (q.error.status === 403 || q.error.status === 402);
  const flatten = (items: ContentItem[]): ContentItem[] =>
    items.flatMap((i) => [i, ...flatten(i.children || [])]);
  return (
    <Guard>
      <PageTitle
        title={
          q.data?.chapter?.title ||
          (bn ? "অধ্যায়ের কনটেন্ট" : "Chapter content")
        }
        sub={
          bn ? "ব্লক ও প্রশ্ন নির্বাচন করুন।" : "Select a block and question."
        }
        back="/library"
      />
      {locked ? (
        <div className="paywall">
          <span className="paywall-icon">
            <Lock />
          </span>
          <h1>
            {bn ? "এই অধ্যায়ের অ্যাক্সেস নেই" : "Chapter access required"}
          </h1>
          <p>
            {bn
              ? "এই অধ্যায়টি পড়তে উপযুক্ত প্ল্যান কিনুন।"
              : "Choose a plan that includes this chapter to continue."}
          </p>
          <Link href="/plans" className="btn btn-primary">
            {bn ? "প্ল্যান দেখুন" : "Explore plans"}
          </Link>
        </div>
      ) : q.isError ? (
        <ErrorBox error={q.error} />
      ) : q.isLoading ? (
        <SkeletonGrid />
      ) : (
        <>
          <div className="reader-meta">
            <span>{q.data?.chapter?.subjectName}</span>
            <ChevronRight size={14} />
            <span>{q.data?.chapter?.paperName}</span>
            <ChevronRight size={14} />
            <span>{q.data?.chapter?.code}</span>
          </div>
          {blocks.length ? (
            blocks.map((block) => (
              <section className="panel block-panel" key={block.id}>
                <div className="block-heading">
                  <span className="block-number">
                    {block.numberLabel || "BLOCK"}
                  </span>
                  <div>
                    <h2>{block.title}</h2>
                    <small>{block.blockType}</small>
                  </div>
                </div>
                <div className="question-list">
                  {flatten(block.items || [])
                    .filter((i) => i.nodeType === "QUESTION" && i.questionId)
                    .map((item, i) => (
                      <Link
                        className="question-list-row"
                        href={`/reader/${item.questionId}`}
                        key={item.id}
                      >
                        <span className="q-index">
                          {item.numberLabel || `Q${i + 1}`}
                        </span>
                        <div>
                          <b>
                            {item.question?.numberLabel ||
                              item.numberLabel ||
                              `Question ${i + 1}`}
                          </b>
                          <div className="question-preview-math">
                            <MathContent
                              html={
                                item.question?.stemPreview ||
                                item.question?.stem ||
                                item.title ||
                                ""
                              }
                            />
                          </div>
                          <small>
                            {item.question?.questionType} ·{" "}
                            {item.question?.marks} marks
                          </small>
                        </div>
                        <ChevronRight />
                      </Link>
                    ))}
                </div>
              </section>
            ))
          ) : (
            <EmptyState
              title={
                bn
                  ? "এই অধ্যায়ে প্রকাশিত ব্লক নেই"
                  : "No published blocks in this chapter"
              }
            />
          )}
        </>
      )}
    </Guard>
  );
}

function SkeletonGrid() {
  return (
    <div className="catalog-grid">
      {[1, 2, 3, 4].map((x) => (
        <div className="skeleton catalog-skeleton" key={x} />
      ))}
    </div>
  );
}
type BookmarkStatus = {
  questionId: string;
  bookmarked: boolean;
  note?: string;
};

export function SearchPage() {
  const bn = useAppStore((s) => s.language === "bn");
  const [q, setQ] = useState("");
  const [type, setType] = useState("");
  const [difficulty, setDifficulty] = useState("");
  const [lang, setLang] = useState("");
  const [subjectId, setSubjectId] = useState("");
  const [paperId, setPaperId] = useState("");
  const [chapterId, setChapterId] = useState("");
  const subjects = useQuery({
    queryKey: ["subjects"],
    queryFn: () => api<Page<Subject>>("/catalog/subjects?page=0&size=100"),
  });
  const papers = useQuery({
    queryKey: ["search-papers", subjectId],
    queryFn: () =>
      api<Page<Paper>>(`/catalog/subjects/${subjectId}/papers?page=0&size=100`),
    enabled: !!subjectId,
  });
  const chapters = useQuery({
    queryKey: ["search-chapters", paperId],
    queryFn: () =>
      api<Page<Chapter>>(`/catalog/papers/${paperId}/chapters?page=0&size=100`),
    enabled: !!paperId,
  });
  const query = useQuery({
    queryKey: [
      "search",
      q,
      type,
      difficulty,
      lang,
      subjectId,
      paperId,
      chapterId,
    ],
    queryFn: () =>
      api<Page<SearchResult>>(
        `/catalog/search?${qs({ q, subjectId: subjectId || undefined, paperId: paperId || undefined, chapterId: chapterId || undefined, type: type || undefined, difficulty: difficulty || undefined, language: lang || undefined, page: 0, size: 30 })}`,
      ),
    enabled: q.trim().length > 0,
  });
  const results = pageItems<SearchResult>(query.data);
  const matchedSubjects = pageItems<Subject>(subjects.data || []).filter(
    (s) =>
      q.trim() &&
      (s.name.toLowerCase().includes(q.toLowerCase()) ||
        s.code.toLowerCase().includes(q.toLowerCase())),
  );
  const noResultKey = useRef("");
  useEffect(() => {
    if (
      query.isSuccess &&
      subjects.isSuccess &&
      q.trim() &&
      results.length === 0 &&
      matchedSubjects.length === 0
    ) {
      const key = [
        q.trim().length,
        type,
        difficulty,
        lang,
        subjectId,
        paperId,
        chapterId,
      ].join("|");
      if (noResultKey.current !== key) {
        noResultKey.current = key;
        const length = q.trim().length;
        trackWebEvent("SEARCH_NO_RESULT", {
          featureKey: "search",
          screenName: "/search",
          queryCategory:
            length <= 3
              ? "1-3 chars"
              : length <= 10
                ? "4-10 chars"
                : "11+ chars",
        });
      }
    }
  }, [
    query.isSuccess,
    subjects.isSuccess,
    results.length,
    matchedSubjects.length,
    q,
    type,
    difficulty,
    lang,
    subjectId,
    paperId,
    chapterId,
  ]);
  return (
    <Guard>
      <PageTitle
        title={bn ? "প্রশ্ন খুঁজুন" : "Search questions"}
        sub={
          bn
            ? "প্রশ্নের শব্দ, নম্বর, বিষয় বা অধ্যায় দিয়ে খুঁজুন।"
            : "Search by question text, number, subject or chapter."
        }
      />
      <div className="search-panel">
        <div className="search-input-wrap">
          <Search />
          <input
            value={q}
            onChange={(e) => setQ(e.target.value)}
            placeholder={
              bn
                ? "প্রশ্নের শব্দ বা নম্বর লিখুন…"
                : "Search keywords or question number…"
            }
          />
        </div>
        <div className="filter-row">
          <select
            value={subjectId}
            onChange={(e) => {
              setSubjectId(e.target.value);
              setPaperId("");
            }}
          >
            <option value="">{bn ? "সব বিষয়" : "All subjects"}</option>
            {pageItems<Subject>(subjects.data || []).map((s) => (
              <option key={s.id} value={s.id}>
                {s.name}
              </option>
            ))}
          </select>
          <select
            value={paperId}
            onChange={(e) => {
              setPaperId(e.target.value);
              setChapterId("");
            }}
            disabled={!subjectId}
          >
            <option value="">{bn ? "সব পেপার" : "All papers"}</option>
            {pageItems<Paper>(papers.data || []).map((p) => (
              <option key={p.id} value={p.id}>
                {p.name}
              </option>
            ))}
          </select>
          <select
            value={chapterId}
            onChange={(e) => setChapterId(e.target.value)}
            disabled={!paperId}
          >
            <option value="">{bn ? "সব অধ্যায়" : "All chapters"}</option>
            {pageItems<Chapter>(chapters.data || []).map((c) => (
              <option key={c.id} value={c.id}>
                {c.code} · {c.title}
              </option>
            ))}
          </select>
          <select value={type} onChange={(e) => setType(e.target.value)}>
            <option value="">
              {bn ? "সব ধরনের প্রশ্ন" : "All question types"}
            </option>
            {["MCQ", "CQ", "NUMERICAL", "SHORT"].map((x) => (
              <option key={x}>{x}</option>
            ))}
          </select>
          <select
            value={difficulty}
            onChange={(e) => setDifficulty(e.target.value)}
          >
            <option value="">{bn ? "সব কঠিনতা" : "All difficulty"}</option>
            {["EASY", "MEDIUM", "HARD"].map((x) => (
              <option key={x}>{x}</option>
            ))}
          </select>
          <select value={lang} onChange={(e) => setLang(e.target.value)}>
            <option value="">{bn ? "সব ভাষা" : "All languages"}</option>
            <option value="bn">বাংলা</option>
            <option value="en">English</option>
          </select>
        </div>
      </div>
      {query.isFetching && (
        <p className="muted">{bn ? "খোঁজা হচ্ছে…" : "Searching…"}</p>
      )}
      {matchedSubjects.length > 0 && (
        <section className="subject-search-results">
          <h2>{bn ? "বিষয়ের সাথে মিল" : "Matching subjects"}</h2>
          {matchedSubjects.map((s) => (
            <Link
              href={`/library/${s.id}/papers`}
              key={s.id}
              className="result-card"
            >
              <div>
                <span className="eyebrow">{s.code}</span>
                <h3>{s.name}</h3>
              </div>
              <ChevronRight />
            </Link>
          ))}
        </section>
      )}
      {query.isError && <ErrorBox error={query.error} />}
      {q.length > 0 &&
      results.length === 0 &&
      !query.isFetching &&
      matchedSubjects.length === 0 ? (
        <EmptyState
          title={bn ? "কোনো প্রশ্ন পাওয়া যায়নি" : "No matching questions"}
        />
      ) : (
        <div className="result-list">
          {results.map((r: SearchResult) => (
            <Link href={`/reader/${r.id}`} className="result-card" key={r.id}>
              <div>
                <span className="eyebrow">
                  {r.subjectName} · {r.chapterCode}
                </span>
                <h3>{r.numberLabel || r.externalId || "Question"}</h3>
                <small>
                  {r.questionType} · {r.difficulty} · {r.marks} marks ·{" "}
                  {r.languageCode}
                </small>
              </div>
              <ChevronRight />
            </Link>
          ))}
        </div>
      )}
      <p className="muted filter-note">
        {bn
          ? "বোর্ড ও পরীক্ষার বছর অনুযায়ী ফিল্টার বর্তমানে সার্ভারের Search API-তে নেই।"
          : "Board/year filters are not currently exposed by the existing Search API."}
      </p>
    </Guard>
  );
}
export function BookmarksPage() {
  const bn = useAppStore((s) => s.language === "bn");
  const qc = useQueryClient();
  const [q, setQ] = useState("");
  const [type, setType] = useState("");
  const query = useQuery({
    queryKey: ["bookmarks", q, type],
    queryFn: () =>
      api<Bookmark[]>(
        `/student/bookmarks/detailed?${qs({ q, type: type || undefined })}`,
      ),
  });
  const noteMutation = useMutation({
    mutationFn: ({ id, note }: { id: string; note: string }) =>
      api(`/student/bookmarks/${id}/note`, {
        method: "PATCH",
        body: JSON.stringify({ note }),
      }),
    onMutate: async ({ id, note }) => {
      await qc.cancelQueries({ queryKey: ["bookmarks", q, type] });
      const previous = qc.getQueryData<Bookmark[]>(["bookmarks", q, type]);
      qc.setQueryData<Bookmark[]>(["bookmarks", q, type], (old) =>
        old?.map((b) => (b.bookmarkId === id ? { ...b, note } : b)),
      );
      return { previous };
    },
    onError: (_e, _v, ctx) => {
      if (ctx?.previous) qc.setQueryData(["bookmarks", q, type], ctx.previous);
    },
    onSettled: () => qc.invalidateQueries({ queryKey: ["bookmarks"] }),
  });
  const remove = useMutation({
    mutationFn: (id: string) =>
      api(`/student/bookmarks/${id}`, { method: "DELETE" }),
    onMutate: async (questionId) => {
      await qc.cancelQueries({ queryKey: ["bookmarks", q, type] });
      const previous = qc.getQueryData<Bookmark[]>(["bookmarks", q, type]);
      qc.setQueryData<Bookmark[]>(["bookmarks", q, type], (old) =>
        old?.filter((b) => b.questionId !== questionId),
      );
      return { previous };
    },
    onError: (_e, _v, ctx) => {
      if (ctx?.previous) qc.setQueryData(["bookmarks", q, type], ctx.previous);
    },
    onSettled: () => qc.invalidateQueries({ queryKey: ["bookmarks"] }),
  });
  return (
    <Guard>
      <PageTitle
        title={bn ? "আমার বুকমার্ক" : "My bookmarks"}
        sub={
          bn
            ? "সংরক্ষিত প্রশ্ন ও ব্যক্তিগত নোট।"
            : "Saved questions and your personal notes."
        }
      />
      <div className="bookmark-filter-bar">
        <div className="search-input-wrap bookmark-search">
          <Search />
          <input
            value={q}
            onChange={(e) => setQ(e.target.value)}
            placeholder={bn ? "বুকমার্ক খুঁজুন" : "Search bookmarks"}
          />
        </div>
        <select value={type} onChange={(e) => setType(e.target.value)}>
          <option value="">{bn ? "সব ধরনের প্রশ্ন" : "All types"}</option>
          {["MCQ", "CQ", "NUMERICAL", "SHORT"].map((x) => (
            <option key={x}>{x}</option>
          ))}
        </select>
      </div>
      {query.isError ? (
        <ErrorBox error={query.error} />
      ) : query.data?.length ? (
        <div className="bookmark-grid">
          {query.data.map((b) => (
            <BookmarkCard
              key={b.bookmarkId}
              item={b}
              onSave={(value) =>
                noteMutation.mutate({ id: b.bookmarkId, note: value })
              }
              onRemove={() => remove.mutate(b.questionId)}
              busy={noteMutation.isPending || remove.isPending}
            />
          ))}
        </div>
      ) : (
        <EmptyState
          title={bn ? "এখনো কোনো বুকমার্ক নেই" : "No bookmarks yet"}
          description={
            bn
              ? "প্রশ্ন পড়ার সময় Bookmark বাটনে চাপ দিন।"
              : "Save questions from the reader to find them here."
          }
          action={
            <Link href="/library" className="btn btn-primary">
              {bn ? "লাইব্রেরি দেখুন" : "Browse library"}
            </Link>
          }
        />
      )}
    </Guard>
  );
}
function BookmarkCard({
  item,
  onSave,
  onRemove,
  busy,
}: {
  item: Bookmark;
  onSave: (s: string) => void;
  onRemove: () => void;
  busy: boolean;
}) {
  const bn = useAppStore((s) => s.language === "bn");
  const lang = useAppStore((s) => s.language);
  const [value, setValue] = useState(item.note || "");
  const access = useQuery({
    queryKey: ["bookmark-question-access", item.questionId, lang],
    queryFn: () =>
      api<QuestionDetail>(
        `/catalog/questions/${item.questionId}?language=${lang}`,
      ),
  });
  const locked =
    access.error instanceof ApiError &&
    (access.error.status === 403 || access.error.status === 402);
  return (
    <article className="bookmark-card">
      <div className="bookmark-card-top">
        <span className="tag">{item.questionType}</span>
        <button
          className="icon-btn danger"
          onClick={onRemove}
          aria-label={bn ? "বুকমার্ক সরান" : "Remove bookmark"}
        >
          <Trash2 size={17} />
        </button>
      </div>
      {access.isLoading ? (
        <div className="skeleton bookmark-preview-skeleton" />
      ) : locked ? (
        <div className="bookmark-locked">
          <Lock size={16} />
          <b>
            {bn
              ? "এই প্রশ্নের অ্যাক্সেসের মেয়াদ শেষ"
              : "Question access expired"}
          </b>
          <Link href="/plans" className="text-link">
            {bn ? "প্ল্যান দেখুন" : "View plans"}
          </Link>
        </div>
      ) : access.data ? (
        <Link href={`/reader/${item.questionId}`}>
          <div className="bookmark-preview">
            <MathContent html={access.data.version?.stem} />
          </div>
          <small>
            {item.subject} · {item.chapter}
          </small>
        </Link>
      ) : (
        <div className="bookmark-preview">
          <small>
            {bn
              ? "প্রশ্নের তথ্য পাওয়া যাচ্ছে না"
              : "Question preview unavailable"}
          </small>
        </div>
      )}
      <textarea
        rows={2}
        value={value}
        onChange={(e) => setValue(e.target.value)}
        placeholder={bn ? "নিজের নোট লিখুন…" : "Add a personal note…"}
      />
      <button
        className="btn btn-secondary btn-sm"
        disabled={busy}
        onClick={() => onSave(value)}
      >
        <Save size={15} />
        {bn ? "নোট সংরক্ষণ" : "Save note"}
      </button>
    </article>
  );
}
export function ReaderPage({ questionId }: { questionId: string }) {
  const bn = useAppStore((s) => s.language === "bn");
  const uiLang = useAppStore((s) => s.language);
  const [contentLang, setContentLang] = useState(uiLang);
  const qc = useQueryClient();
  const router = useRouter();
  const [showSolution, setShowSolution] = useState(true);
  const [note, setNote] = useState("");
  const [font, setFont] = useState(18);
  const [selected, setSelected] = useState<string | null>(null);
  const [noteMessage, setNoteMessage] = useState("");
  const q = useQuery({
    queryKey: ["question", questionId, contentLang],
    queryFn: () =>
      api<QuestionDetail>(
        `/catalog/questions/${questionId}?language=${contentLang}`,
      ),
  });
  useEffect(() => {
    if (q.data && typeof window !== "undefined") {
      localStorage.setItem(
        "hsc_last_read",
        JSON.stringify({
          id: questionId,
          title: `${q.data.chapterCode} · ${q.data.questionType}`,
          at: Date.now(),
        }),
      );
    }
  }, [q.data, questionId]);
  const chapter = useQuery({
    queryKey: ["chapter-sequence", q.data?.chapterId, contentLang],
    queryFn: () =>
      api<ChapterContentResponse>(
        `/catalog/chapters/${q.data!.chapterId}/content?language=${contentLang}`,
      ),
    enabled: !!q.data?.chapterId,
  });
  const bm = useQuery({
    queryKey: ["bookmark-status", questionId],
    queryFn: () => api<BookmarkStatus>(`/student/bookmarks/${questionId}`),
    retry: false,
  });
  const toggle = useMutation({
    mutationFn: () =>
      bm.data?.bookmarked
        ? api(`/student/bookmarks/${questionId}`, { method: "DELETE" })
        : api(`/student/bookmarks/${questionId}`, {
            method: "PUT",
            body: JSON.stringify({ note }),
          }),
    onMutate: async () => {
      await qc.cancelQueries({ queryKey: ["bookmark-status", questionId] });
      const previous = qc.getQueryData<BookmarkStatus>([
        "bookmark-status",
        questionId,
      ]);
      qc.setQueryData<BookmarkStatus>(["bookmark-status", questionId], {
        questionId,
        bookmarked: !previous?.bookmarked,
      });
      return { previous };
    },
    onError: (_e, _v, ctx) => {
      if (ctx?.previous)
        qc.setQueryData(["bookmark-status", questionId], ctx.previous);
    },
    onSettled: () => {
      qc.invalidateQueries({ queryKey: ["bookmark-status", questionId] });
      qc.invalidateQueries({ queryKey: ["bookmarks"] });
    },
  });
  const saveNote = useMutation({
    mutationFn: () =>
      api(`/student/bookmarks/${questionId}`, {
        method: "PUT",
        body: JSON.stringify({ note }),
      }),
    onSuccess: () => {
      setNoteMessage(bn ? "নোট সংরক্ষণ হয়েছে" : "Note saved");
      qc.invalidateQueries({ queryKey: ["bookmark-status", questionId] });
      qc.invalidateQueries({ queryKey: ["bookmarks"] });
    },
  });
  const flatten = (items: ContentItem[]): ContentItem[] =>
    items.flatMap((i) => [
      ...(i.nodeType === "QUESTION" && i.questionId ? [i] : []),
      ...flatten(i.children || []),
    ]);
  const sequence: ContentItem[] =
    chapter.data?.blocks?.flatMap((b: Block) => flatten(b.items || [])) || [];
  const currentIndex = sequence.findIndex((i) => i.questionId === questionId);
  const prev = currentIndex > 0 ? sequence[currentIndex - 1] : null;
  const next =
    currentIndex >= 0 && currentIndex < sequence.length - 1
      ? sequence[currentIndex + 1]
      : null;
  const currentItem = sequence.find((i) => i.questionId === questionId);
  const d = q.data;
  const isLocked =
    q.error instanceof ApiError &&
    (q.error.status === 403 || q.error.status === 402);
  return (
    <Guard>
      <div className="reader-page-head">
        <Link href="/library" className="back-link">
          <ArrowLeft size={17} />
          {bn ? "লাইব্রেরি" : "Library"}
        </Link>
        <div className="reader-controls">
          <button
            className="btn btn-secondary btn-sm"
            onClick={() => setContentLang(contentLang === "bn" ? "en" : "bn")}
          >
            {contentLang === "bn" ? "English" : "বাংলা"}
          </button>
          <button
            className="icon-btn"
            onClick={() => setFont((v) => Math.max(14, v - 1))}
          >
            A−
          </button>
          <button
            className="icon-btn"
            onClick={() => setFont((v) => Math.min(26, v + 1))}
          >
            A+
          </button>
        </div>
      </div>
      {q.isLoading ? (
        <div className="skeleton reader-skeleton" />
      ) : isLocked ? (
        <div className="paywall">
          <span className="paywall-icon">
            <Lock size={30} />
          </span>
          <h1>
            {bn
              ? "এই প্রশ্নটি দেখতে প্ল্যান প্রয়োজন"
              : "A plan is required to view this content"}
          </h1>
          <p>
            {bn
              ? "এই অধ্যায়ের অ্যাক্সেস পেতে উপযুক্ত প্ল্যান কিনুন।"
              : "Choose a plan that includes this chapter to continue reading."}
          </p>
          <Link href="/plans" className="btn btn-primary">
            {bn ? "প্ল্যান দেখুন" : "Explore plans"}
          </Link>
        </div>
      ) : q.isError ? (
        <ErrorBox error={q.error} />
      ) : (
        d && (
          <article className="reader-paper">
            <div className="reader-paper-top">
              <span className="tag">
                {currentItem?.numberLabel || d.chapterCode}
              </span>
              <span className="tag">{d.questionType}</span>
              <span className="tag">{d.difficulty}</span>
              <span className="tag">{d.version?.marks} marks</span>
              {currentItem?.question?.sourceLabel && (
                <span className="tag">{currentItem.question.sourceLabel}</span>
              )}
              {currentItem?.question?.sourceYear && (
                <span className="tag">{currentItem.question.sourceYear}</span>
              )}
            </div>
            <div className="reader-paper-title">
              <div>
                <span className="eyebrow">{bn ? "প্রশ্ন" : "QUESTION"}</span>
                <h1>
                  {currentItem?.numberLabel || d.chapterCode} · {d.questionType}
                </h1>
              </div>
              <button
                className={`btn ${bm.data?.bookmarked ? "btn-saved" : "btn-secondary"}`}
                onClick={() => toggle.mutate()}
                disabled={toggle.isPending}
              >
                {bm.data?.bookmarked ? <BookmarkCheck /> : <BookmarkIcon />}
                {bm.data?.bookmarked
                  ? bn
                    ? "সংরক্ষিত"
                    : "Saved"
                  : bn
                    ? "বুকমার্ক"
                    : "Bookmark"}
              </button>
            </div>
            <div className="question-stem" style={{ fontSize: font }}>
              <MathContent html={d.version?.stem} />
            </div>
            {d.version?.media?.map((m) => (
              <figure key={m.id} className="media-figure">
                <MediaImage
                  assetId={m.id}
                  alt={m.altText || m.caption || "Question diagram"}
                  className="reader-media"
                />
                <figcaption>{m.caption || m.altText}</figcaption>
              </figure>
            ))}
            {d.version?.options?.length ? (
              <div className="mcq-options">
                {d.version.options.map((o) => (
                  <button
                    type="button"
                    className={`mcq-option ${selected === o.id ? "selected" : ""} ${selected && o.correct ? "correct" : ""}`}
                    key={o.id}
                    onClick={() => setSelected(o.id)}
                  >
                    <b>{o.optionKey}.</b>
                    <MathContent html={o.optionText} />
                  </button>
                ))}
                {selected && (
                  <>
                    <p className="muted">
                      {d.version?.options.find((o) => o.id === selected)
                        ?.correct
                        ? bn
                          ? "সঠিক উত্তর!"
                          : "Correct answer!"
                        : bn
                          ? "আবার চেষ্টা করুন।"
                          : "Try again."}
                    </p>
                    {d.version?.explanations?.find(
                      (x) => x.languageCode === contentLang,
                    )?.explanation && (
                      <div className="notice">
                        <MathContent
                          html={
                            d.version.explanations.find(
                              (x) => x.languageCode === contentLang,
                            )?.explanation
                          }
                        />
                      </div>
                    )}
                  </>
                )}
              </div>
            ) : null}
            <div className="reader-toolbar">
              <span>
                {d.version?.languageCode?.toUpperCase()} · v
                {d.version?.versionNo}
              </span>
              <button
                className="text-link"
                onClick={() => setShowSolution(!showSolution)}
              >
                {showSolution
                  ? bn
                    ? "সমাধান লুকান"
                    : "Hide solution"
                  : bn
                    ? "সমাধান দেখুন"
                    : "Show solution"}
              </button>
            </div>
            {showSolution && (
              <section className="solution-section">
                <h2>
                  {bn ? "ধাপে ধাপে সমাধান" : "Step-by-step solution"}{" "}
                  {d.solution?.version?.languageCode && (
                    <span className="tag">
                      {d.solution.version.languageCode.toUpperCase()}
                    </span>
                  )}
                </h2>
                {d.solution?.version ? (
                  <>
                    <p className="solution-summary">
                      {d.solution.version.summary}
                    </p>
                    {d.solution.version.steps?.map((s, i) => (
                      <div className="solution-step" key={s.id}>
                        <span className="step-dot">{s.stepNo || i + 1}</span>
                        <div>
                          {s.title && <h3>{s.title}</h3>}
                          <MathContent html={s.body} />
                          {s.media?.map((m) => (
                            <MediaImage
                              key={m.id}
                              assetId={m.id}
                              alt={m.altText || "Solution diagram"}
                              className="solution-image"
                            />
                          ))}
                        </div>
                      </div>
                    ))}
                    {d.solution.version.finalAnswer && (
                      <div className="final-answer">
                        <b>{bn ? "চূড়ান্ত উত্তর" : "Final answer"}</b>
                        <MathContent html={d.solution.version.finalAnswer} />
                      </div>
                    )}
                  </>
                ) : (
                  <div className="notice">
                    {bn
                      ? "এই ভাষায় সমাধান এখনো প্রকাশিত হয়নি।"
                      : "A published solution is not available in this language yet."}
                  </div>
                )}
              </section>
            )}
            <div className="reader-note">
              <label>{bn ? "নিজের নোট" : "Personal note"}</label>
              <textarea
                rows={2}
                value={note}
                onChange={(e) => setNote(e.target.value)}
                placeholder={
                  bn
                    ? "এই প্রশ্ন সম্পর্কে নোট লিখুন…"
                    : "Write a note about this question…"
                }
              />
              <button
                className="btn btn-secondary btn-sm"
                onClick={() => saveNote.mutate()}
                disabled={saveNote.isPending}
              >
                {bn ? "নোট সংরক্ষণ" : "Save note"}
              </button>
              {noteMessage && <small className="muted">{noteMessage}</small>}
            </div>
            <div className="reader-pagination">
              <button
                className="btn btn-secondary"
                disabled={!prev}
                onClick={() =>
                  prev && router.push(`/reader/${prev.questionId}`)
                }
              >
                <ArrowLeft size={16} />
                {bn ? "আগের প্রশ্ন" : "Previous question"}
              </button>
              <button
                className="btn btn-secondary"
                disabled={!next}
                onClick={() =>
                  next && router.push(`/reader/${next.questionId}`)
                }
              >
                {bn ? "পরের প্রশ্ন" : "Next question"}
                <ArrowRight size={16} />
              </button>
            </div>
          </article>
        )
      )}
    </Guard>
  );
}

export function PlansPage() {
  const bn = useAppStore((s) => s.language === "bn");
  const q = useQuery({
    queryKey: ["public-plans"],
    queryFn: () => api<Plan[]>("/plans"),
  });
  return (
    <div className="container page-pad">
      <PageTitle
        title={bn ? "প্ল্যান ও বান্ডেল" : "Plans & bundles"}
        sub={
          bn
            ? "আপনার প্রয়োজন অনুযায়ী অ্যাক্সেস বেছে নিন।"
            : "Choose access that matches your study goals."
        }
      />
      {q.isLoading ? (
        <SkeletonGrid />
      ) : q.isError ? (
        <ErrorBox error={q.error} />
      ) : q.data?.length ? (
        <div className="plan-grid">
          {q.data
            .filter((p) => p.active)
            .map((p) => (
              <PlanCard key={p.id} plan={p} />
            ))}
        </div>
      ) : (
        <EmptyState
          title={bn ? "এখন কোনো প্ল্যান নেই" : "No active plans available"}
        />
      )}
    </div>
  );
}
export function CheckoutPage() {
  const bn = useAppStore((s) => s.language === "bn");
  const params = useSearchParams();
  const planId = params.get("planId");
  const router = useRouter();
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState("");
  const [paymentLink, setPaymentLink] = useState("");
  const plans = useQuery({
    queryKey: ["public-plans"],
    queryFn: () => api<Plan[]>("/plans"),
  });
  const plan = plans.data?.find((p) => p.id === planId);
  async function checkout() {
    if (!planId) return;
    trackWebEvent("SUBSCRIPTION_FUNNEL", {
      stage: "CHECKOUT_STARTED",
      featureKey: "checkout",
      screenName: "/checkout",
    });
    const popup = window.open("about:blank", "_blank");
    if (popup) popup.opener = null;
    setBusy(true);
    setErr("");
    setPaymentLink("");
    try {
      const d = await api<ManualPortalCreate>(
        "/student/manual-payment-portal",
        { method: "POST", body: JSON.stringify({ planId }) },
      );
      const url = new URL(
        d.portalUrl,
        process.env.NEXT_PUBLIC_PAYMENT_PORTAL_BASE_URL ||
          process.env.NEXT_PUBLIC_API_BASE_URL ||
          window.location.origin,
      ).toString();
      if (popup) {
        popup.location.href = url;
        router.push("/transactions");
      } else setPaymentLink(url);
    } catch (e: unknown) {
      popup?.close();
      setErr(getErrorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  return (
    <Guard>
      <PageTitle title={bn ? "চেকআউট" : "Checkout"} back="/plans" />
      {err && <Alert message={err} />}
      {paymentLink && (
        <div className="notice">
          <p>
            {bn
              ? "পেমেন্ট পোর্টাল নতুন ট্যাবে খোলা যায়নি। নিচের লিংকে ক্লিক করুন।"
              : "The payment window was blocked. Open the payment link below."}
          </p>
          <a
            className="btn btn-primary"
            href={paymentLink}
            target="_blank"
            rel="noreferrer"
          >
            {bn ? "পেমেন্ট পোর্টাল খুলুন" : "Open payment portal"}{" "}
            <ArrowRight />
          </a>
          <Link className="text-link" href="/transactions">
            {bn ? "লেনদেনের ইতিহাস দেখুন" : "View transaction history"}{" "}
            <ArrowRight size={15} />
          </Link>
        </div>
      )}
      {!plan && plans.isLoading ? (
        <div className="skeleton card-skeleton" />
      ) : plan ? (
        <div className="checkout-grid">
          <section className="panel">
            <h2>{bn ? "পেমেন্ট" : "Payment"}</h2>
            <div className="payment-choice chosen payment-choice-single">
              <span className="payment-choice-icon">
                <ShieldCheck size={20} />
              </span>
              <span>
                <b>{bn ? "পেমেন্ট (Payment)" : "Payment"}</b>
                <small>
                  {bn
                    ? "bKash · Nagad · Rocket ব্যবহার করে পেমেন্ট সম্পন্ন করুন।"
                    : "Pay securely using bKash · Nagad · Rocket."}
                </small>
              </span>
            </div>
            <p className="muted">
              {bn
                ? "পরবর্তী ধাপে পেমেন্ট পোর্টালে প্রয়োজনীয় নির্দেশনা ও তথ্য দেওয়া হবে।"
                : "You will see the payment instructions and required details on the next page."}
            </p>
            <button
              onClick={checkout}
              disabled={busy}
              className="btn btn-primary btn-lg btn-block"
            >
              {busy
                ? bn
                  ? "প্রসেস হচ্ছে…"
                  : "Processing…"
                : bn
                  ? "পেমেন্টে এগিয়ে যান"
                  : "Continue to Payment"}{" "}
              <ArrowRight />
            </button>
          </section>
          <aside className="panel order-summary">
            <h2>{bn ? "অর্ডার সারাংশ" : "Order summary"}</h2>
            <h3>{plan.name}</h3>
            <p>{plan.description}</p>
            <div className="summary-row">
              <span>{bn ? "মেয়াদ" : "Duration"}</span>
              <b>
                {plan.durationDays} {bn ? "দিন" : "days"}
              </b>
            </div>
            <div className="summary-row total">
              <span>{bn ? "মোট" : "Total"}</span>
              <b>
                {new Intl.NumberFormat("en-BD", {
                  style: "currency",
                  currency: plan.currency || "BDT",
                }).format(plan.salePriceMinor / 100)}
              </b>
            </div>
          </aside>
        </div>
      ) : (
        <EmptyState
          title={bn ? "প্ল্যান পাওয়া যায়নি" : "Plan not found"}
          action={
            <Link href="/plans" className="btn btn-primary">
              {bn ? "প্ল্যান দেখুন" : "Browse plans"}
            </Link>
          }
        />
      )}
    </Guard>
  );
}
export function ProfilePage() {
  const bn = useAppStore((s) => s.language === "bn");
  const setLanguage = useAppStore((s) => s.setLanguage);
  const qc = useQueryClient();
  const q = useQuery({
    queryKey: ["profile"],
    queryFn: () => api<Profile>("/student/profile"),
  });
  const [edit, setEdit] = useState(false);
  const [form, setForm] = useState<Partial<Profile> | null>(null);
  const [err, setErr] = useState("");

  async function save(e: React.FormEvent) {
    e.preventDefault();
    if (!form) return;
    setErr("");
    try {
      const d = await api<Profile>("/student/profile", {
        method: "PATCH",
        body: JSON.stringify({
          displayName: form.displayName,
          phone: form.phone,
          bio: form.bio,
          preferredVersion: form.preferredVersion || "BANGLA_VERSION",
        }),
      });
      qc.setQueryData(["profile"], d);
      setLanguage(d.preferredVersion === "ENGLISH_VERSION" ? "en" : "bn");
      setEdit(false);
    } catch (e: unknown) {
      setErr(getErrorMessage(e, "Failed to update profile"));
    }
  }

  const profile = q.data;

  return (
    <Guard>
      <PageTitle
        title={bn ? "প্রোফাইল ও সেটিংস" : "Profile & settings"}
        sub={
          bn
            ? "ব্যক্তিগত তথ্য, অ্যাক্সেস ও নিরাপত্তা।"
            : "Personal information, access and security."
        }
      />
      {q.isLoading ? (
        <div className="container page-pad">
          <div className="skeleton card-skeleton" />
        </div>
      ) : q.isError || !profile ? (
        <ErrorBox error={q.error} />
      ) : (
        <div className="profile-grid">
          <section className="panel profile-main">
            <div className="profile-hero">
              <ProfileAvatar
                hasAvatar={!!profile.avatarUrl}
                version={profile.avatarUrl}
                onUploaded={() => {
                  qc.invalidateQueries({ queryKey: ["profile"] });
                  qc.invalidateQueries({ queryKey: ["header-profile"] });
                }}
              />
              <div>
                <h2>{profile.displayName}</h2>
                <p>{profile.email}</p>
                <span className="status-pill">{profile.status}</span>
              </div>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => {
                  setForm({ ...profile });
                  setEdit((prev) => !prev);
                }}
              >
                {bn ? "সম্পাদনা" : "Edit profile"}
              </button>
            </div>
            {err && <Alert message={err} />}
            {edit ? (
              <form className="form-grid" onSubmit={save}>
                <label>
                  {bn ? "নাম" : "Display name"}
                  <input
                    required
                    value={form?.displayName || ""}
                    onChange={(e) =>
                      setForm((prev) => ({
                        ...(prev ?? {}),
                        displayName: e.target.value,
                      }))
                    }
                  />
                </label>
                <label>
                  {bn ? "ফোন" : "Phone"}
                  <input
                    value={form?.phone || ""}
                    onChange={(e) =>
                      setForm((prev) => ({
                        ...(prev ?? {}),
                        phone: e.target.value,
                      }))
                    }
                  />
                </label>
                <label className="full-field">
                  {bn ? "আপনার সম্পর্কে" : "Bio"}
                  <textarea
                    value={form?.bio || ""}
                    onChange={(e) =>
                      setForm((prev) => ({
                        ...(prev ?? {}),
                        bio: e.target.value,
                      }))
                    }
                  />
                </label>
                <label>
                  {bn ? "কনটেন্ট ভাষা" : "Content language"}
                  <select
                    value={form?.preferredVersion || "BANGLA_VERSION"}
                    onChange={(e) =>
                      setForm((prev) => ({
                        ...(prev ?? {}),
                        preferredVersion: e.target.value,
                      }))
                    }
                  >
                    <option value="BANGLA_VERSION">বাংলা</option>
                    <option value="ENGLISH_VERSION">English</option>
                  </select>
                </label>
                <div className="form-actions">
                  <button type="submit" className="btn btn-primary">
                    {bn ? "সংরক্ষণ" : "Save changes"}
                  </button>
                  <button
                    type="button"
                    className="btn btn-secondary"
                    onClick={() => setEdit(false)}
                  >
                    {bn ? "বাতিল" : "Cancel"}
                  </button>
                </div>
              </form>
            ) : (
              <div className="profile-details">
                <div>
                  <small>{bn ? "ফোন" : "Phone"}</small>
                  <b>{profile.phone || "—"}</b>
                </div>
                <div>
                  <small>{bn ? "অ্যাকাউন্ট তৈরি" : "Joined"}</small>
                  <b>{profile.createdAt?.slice(0, 10) || "—"}</b>
                </div>
                <div>
                  <small>{bn ? "ইমেইল যাচাই" : "Email verified"}</small>
                  <b>
                    {profile.security?.emailVerified
                      ? "Verified"
                      : "Not verified"}
                  </b>
                </div>
                <div>
                  <small>{bn ? "সক্রিয় ডিভাইস" : "Active devices"}</small>
                  <b>{profile.security?.activeDevices ?? 0}</b>
                </div>
                <div>
                  <small>
                    {bn ? "সর্বশেষ ডিভাইস কার্যক্রম" : "Last device activity"}
                  </small>
                  <b>
                    {profile.security?.lastDeviceSeenAt?.slice(0, 16) || "—"}
                  </b>
                </div>
              </div>
            )}
          </section>
          <aside className="panel">
            <h2>{bn ? "বর্তমান প্ল্যান" : "Current plan"}</h2>
            <h3>
              {profile.activePlan ||
                (bn ? "কোনো সক্রিয় প্ল্যান নেই" : "No active plan")}
            </h3>
            <p>{profile.planStatus || "—"}</p>
            <small>
              {profile.planExpiresAt
                ? `${bn ? "মেয়াদ" : "Expires"}: ${profile.planExpiresAt}`
                : ""}
            </small>
            <Link className="btn btn-primary btn-block" href="/plans">
              {bn ? "প্ল্যান দেখুন" : "Explore plans"}
            </Link>
          </aside>
          <section className="panel">
            <div className="panel-heading">
              <h2>{bn ? "নিরাপত্তা" : "Security"}</h2>
              <ShieldCheck />
            </div>
            <p>
              {bn
                ? "পাসওয়ার্ড ও ডিভাইস সেশন পরিচালনা করুন।"
                : "Manage your password and active sessions."}
            </p>
            <Link className="settings-link" href="/devices">
              <Smartphone />
              {bn ? "ডিভাইস পরিচালনা" : "Manage devices"} <ChevronRight />
            </Link>
            <Link className="settings-link" href="/support">
              <ShieldCheck />
              {bn ? "সহায়তা ও সাপোর্ট" : "Help & support"} <ChevronRight />
            </Link>
            <ChangePassword bn={bn} />
          </section>
          <section className="panel">
            <h2>{bn ? "সাম্প্রতিক বুকমার্ক" : "Recent bookmarks"}</h2>
            {profile.recentBookmarks?.slice(0, 5).map((b) => (
              <Link
                className="compact-row"
                key={b.id}
                href={`/reader/${b.questionId}`}
              >
                <BookmarkIcon />
                <div>
                  <b>{bn ? "সংরক্ষিত প্রশ্ন" : "Saved question"}</b>
                  <small>
                    {b.subject} · {b.chapter || ""}
                  </small>
                </div>
                <ChevronRight />
              </Link>
            ))}
            <Link className="text-link" href="/bookmarks">
              {bn ? "সব বুকমার্ক" : "All bookmarks"} <ArrowRight size={15} />
            </Link>
          </section>
          <section className="panel">
            <h2>{bn ? "সাম্প্রতিক লেনদেন" : "Recent transactions"}</h2>
            {profile.transactions?.slice(0, 5).map((t) => (
              <div className="transaction-row" key={t.id}>
                <div>
                  <b>{t.planName}</b>
                  <small>
                    {t.status} · {t.appliedAt?.slice(0, 10)}
                  </small>
                </div>
                <b>
                  {(t.amountMinor / 100).toLocaleString()} {t.currency}
                </b>
              </div>
            ))}
            <Link href="/transactions" className="text-link">
              {bn ? "সব লেনদেন" : "All transactions"} <ArrowRight size={16} />
            </Link>
          </section>
        </div>
      )}
    </Guard>
  );
}
function ChangePassword({ bn }: { bn: boolean }) {
  const [open, setOpen] = useState(false);
  const [current, setCurrent] = useState("");
  const [next, setNext] = useState("");
  const [msg, setMsg] = useState("");
  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setMsg("");
    try {
      await api("/student/profile/password", {
        method: "POST",
        body: JSON.stringify({ currentPassword: current, newPassword: next }),
      });
      setMsg(bn ? "পাসওয়ার্ড পরিবর্তন হয়েছে" : "Password changed");
      setOpen(false);
    } catch (e: unknown) {
      setMsg(getErrorMessage(e));
    }
  }
  return (
    <div className="change-password">
      <button
        type="button"
        className="settings-link"
        onClick={() => setOpen(!open)}
      >
        {bn ? "পাসওয়ার্ড পরিবর্তন" : "Change password"} <ChevronRight />
      </button>
      {msg && <p className="muted">{msg}</p>}
      {open && (
        <form className="form-stack" onSubmit={submit}>
          <label>
            {bn ? "বর্তমান পাসওয়ার্ড" : "Current password"}
            <input
              type="password"
              required
              value={current}
              onChange={(e) => setCurrent(e.target.value)}
            />
          </label>
          <label>
            {bn ? "নতুন পাসওয়ার্ড" : "New password"}
            <input
              type="password"
              minLength={8}
              required
              value={next}
              onChange={(e) => setNext(e.target.value)}
            />
          </label>
          <button type="submit" className="btn btn-primary">
            {bn ? "আপডেট করুন" : "Update password"}
          </button>
        </form>
      )}
    </div>
  );
}
function TransactionRow({ item, bn }: { item: Transaction; bn: boolean }) {
  const [error, setError] = useState("");
  async function openDetails() {
    const popup = window.open("about:blank", "_blank");
    if (popup) popup.opener = null;
    try {
      const d = await api<{ url: string }>(
        `/student/transactions/${item.id}/detail-link`,
        { method: "POST" },
      );
      const url = new URL(
        d.url,
        process.env.NEXT_PUBLIC_PAYMENT_PORTAL_BASE_URL ||
          process.env.NEXT_PUBLIC_API_BASE_URL ||
          window.location.origin,
      ).toString();
      if (popup) popup.location.href = url;
      else
        setError(
          bn
            ? "পপ-আপ ব্লক হয়েছে। আবার চেষ্টা করুন।"
            : "The popup was blocked. Please try again.",
        );
    } catch (e: unknown) {
      popup?.close();
      setError(getErrorMessage(e));
    }
  }
  return (
    <div className="panel transaction-row">
      <div>
        <b>{item.planName}</b>
        <small>
          {item.referenceCode || item.transactionId || item.id} ·{" "}
          {item.paymentMethod || item.source}
        </small>
        <small>
          {item.status} · {item.entitlementStatus}
        </small>
        {error && <small className="error-text">{error}</small>}
      </div>
      <div className="transaction-amount">
        <b>
          {(item.amountMinor / 100).toLocaleString()} {item.currency}
        </b>
        <small>
          {item.expiresAt
            ? `${bn ? "মেয়াদ" : "Expires"} ${item.expiresAt}`
            : ""}
        </small>
        <button type="button" className="text-link" onClick={openDetails}>
          {bn ? "বিস্তারিত" : "Details"} <ArrowRight size={14} />
        </button>
      </div>
    </div>
  );
}
export function TransactionsPage() {
  const bn = useAppStore((s) => s.language === "bn");
  const params = useSearchParams();
  const orderId = params.get("orderId");
  const status = useQuery({
    queryKey: ["order-status", orderId],
    queryFn: () => api<PaymentStatus>(`/student/orders/${orderId}`),
    enabled: !!orderId,
    refetchInterval: (q) =>
      q.state.data &&
      ["PAID", "SUCCESS", "FAILED", "CANCELLED", "EXPIRED"].includes(
        String(q.state.data.status).toUpperCase(),
      )
        ? false
        : 5000,
  });
  const q = useQuery({
    queryKey: ["transactions"],
    queryFn: () => api<Transaction[]>("/student/transactions"),
  });
  return (
    <Guard>
      <PageTitle
        title={bn ? "লেনদেনের ইতিহাস" : "Transaction history"}
        back="/profile"
      />
      {orderId && (
        <section className="panel order-poll">
          <div className="panel-heading">
            <h2>{bn ? "পেমেন্ট স্ট্যাটাস" : "Payment status"}</h2>
            <span className="status-pill">
              {status.data?.status || (bn ? "যাচাই হচ্ছে" : "Checking")}
            </span>
          </div>
          {status.isLoading ? (
            <p>
              {bn ? "পেমেন্ট যাচাই করা হচ্ছে…" : "Checking payment status…"}
            </p>
          ) : status.isError ? (
            <ErrorBox error={status.error} />
          ) : (
            <>
              <p>
                {bn ? "অর্ডার" : "Order"}: {status.data?.orderCode || orderId}
              </p>
              <p>
                {bn ? "অ্যাক্সেস" : "Entitlement"}:{" "}
                {status.data?.entitlementStatus || "—"}
              </p>
              {["PAID", "SUCCESS"].includes(
                String(status.data?.status).toUpperCase(),
              ) ? (
                <div className="success-alert">
                  {bn
                    ? "পেমেন্ট সফল হয়েছে। আপনার অ্যাক্সেস আপডেট হয়েছে।"
                    : "Payment successful. Your access has been updated."}
                </div>
              ) : (
                <p className="muted">
                  {bn
                    ? "স্ট্যাটাস পরিবর্তন হলে এখানে স্বয়ংক্রিয়ভাবে দেখাবে।"
                    : "This panel refreshes automatically while payment is pending."}
                </p>
              )}
            </>
          )}
        </section>
      )}
      {q.isLoading ? (
        <SkeletonGrid />
      ) : q.isError ? (
        <ErrorBox error={q.error} />
      ) : q.data?.length ? (
        q.data.map((t) => <TransactionRow key={t.id} item={t} bn={bn} />)
      ) : (
        <EmptyState
          title={bn ? "কোনো লেনদেন নেই" : "No transactions yet"}
          action={
            <Link href="/plans" className="btn btn-primary">
              {bn ? "প্ল্যান দেখুন" : "Browse plans"}
            </Link>
          }
        />
      )}
    </Guard>
  );
}

export function DevicesPage() {
  const bn = useAppStore((s) => s.language === "bn");
  const q = useQuery({
    queryKey: ["devices"],
    queryFn: () => api<Device[]>("/student/devices"),
  });
  const policy = useQuery({
    queryKey: ["device-policy"],
    queryFn: () =>
      api<{
        maxActiveDevices: number;
        userResetLimit: number;
        resetWindowDays: number;
        updatedAt: string;
      }>("/student/device-policy"),
  });
  return (
    <Guard>
      <PageTitle
        title={bn ? "ডিভাইস পরিচালনা" : "Device management"}
        back="/profile"
      />
      <div className="panel">
        <div className="panel-heading">
          <h2>{bn ? "সক্রিয় ডিভাইস" : "Active devices"}</h2>
          <span className="tag">
            {q.data?.length || 0} / {policy.data?.maxActiveDevices || "—"}
          </span>
        </div>
        {q.data?.map((d) => (
          <div className="device-row" key={d.id}>
            <Smartphone />
            <div>
              <b>{d.deviceName || d.platform}</b>
              <small>
                {d.platform} · {d.lastSeenAt || d.firstRegisteredAt}
              </small>
            </div>
            <span className="status-pill">
              {d.status}
              {d.current ? " · CURRENT" : ""}
            </span>
          </div>
        ))}
        <p className="muted device-note">
          {bn
            ? "এই তালিকায় Android অ্যাপে নিবন্ধিত ডিভাইসগুলো দেখানো হয়। ওয়েব সেশন বন্ধ করতে উপরের লগআউট ব্যবহার করুন।"
            : "This list contains devices registered by the Android app. Use Sign out in the header to end this web session."}
        </p>
      </div>
    </Guard>
  );
}

export function PlanDetailPage({ planId }: { planId: string }) {
  const bn = useAppStore((s) => s.language === "bn");
  const plan = useQuery({
    queryKey: ["plan", planId],
    queryFn: () => api<Plan>(`/plans/${planId}`),
  });
  const subjects = useQuery({
    queryKey: ["subjects"],
    queryFn: () => api<Page<Subject>>("/catalog/subjects?page=0&size=100"),
  });
  const bookQueries = useMemo(
    () =>
      pageItems<Subject>(subjects.data || []).map((s) => ({
        queryKey: ["books-for-plan", s.id],
        queryFn: () =>
          api<Page<Book>>(`/catalog/subjects/${s.id}/books?page=0&size=100`),
      })),
    [subjects.data],
  );
  const bookResults = useQueries({ queries: bookQueries });
  const allBooks = bookResults.flatMap((r) => pageItems<Book>(r.data || []));
  const included = allBooks.filter((b) => plan.data?.bookIds?.includes(b.id));
  const resourceBook = allBooks.find((b) => b.id === plan.data?.resourceId);
  const resourceSubject = pageItems<Subject>(subjects.data || []).find(
    (s) => s.id === plan.data?.resourceId,
  );
  return (
    <div className="container page-pad">
      <PageTitle
        title={plan.data?.name || (bn ? "প্ল্যানের বিস্তারিত" : "Plan details")}
        back="/plans"
      />
      {plan.isLoading ? (
        <div className="skeleton card-skeleton" />
      ) : plan.isError ? (
        <ErrorBox error={plan.error} />
      ) : (
        plan.data && (
          <div className="checkout-grid">
            <section className="panel">
              <span className="eyebrow">
                {plan.data.planType.replaceAll("_", " ")}
              </span>
              <h2>{plan.data.name}</h2>
              <p>
                {plan.data.description ||
                  (bn
                    ? "নির্বাচিত একাডেমিক কনটেন্টে নির্দিষ্ট সময়ের অ্যাক্সেস।"
                    : "Time-limited access to selected academic content.")}
              </p>
              {resourceSubject && (
                <div className="included-subject">
                  <span className="tag">
                    {bn ? "অন্তর্ভুক্ত বিষয়" : "Included subject"}
                  </span>
                  <b>{resourceSubject.name}</b>
                </div>
              )}
              <h3>{bn ? "অন্তর্ভুক্ত বই" : "Included books"}</h3>
              {(included.length ? included : resourceBook ? [resourceBook] : [])
                .length ? (
                (included.length
                  ? included
                  : resourceBook
                    ? [resourceBook]
                    : []
                ).map((b) => (
                  <div className="chapter-row" key={b.id}>
                    <BookOpen />
                    <div>
                      <b>{bn ? b.titleBn || b.title : b.titleEn || b.title}</b>
                      <small>{b.publisher || "HSC Academic Solution"}</small>
                    </div>
                  </div>
                ))
              ) : (
                <p className="muted">
                  {plan.data.bookIds?.length
                    ? `${plan.data.bookIds.length} ${bn ? "টি বই এই প্ল্যানে অন্তর্ভুক্ত" : "books are included in this plan"}`
                    : bn
                      ? "প্ল্যানের বর্ণনায় অন্তর্ভুক্ত কনটেন্ট উল্লেখ করা হয়েছে।"
                      : "Included content is described in the plan details."}
                </p>
              )}
            </section>
            <aside className="panel order-summary">
              <h2>{bn ? "প্ল্যান সারাংশ" : "Plan summary"}</h2>
              <h3>{plan.data.name}</h3>
              <div className="price-line">
                <strong>
                  {new Intl.NumberFormat(bn ? "bn-BD" : "en-BD", {
                    style: "currency",
                    currency: plan.data.currency || "BDT",
                    maximumFractionDigits: 0,
                  }).format(plan.data.salePriceMinor / 100)}
                </strong>
                {plan.data.originalPriceMinor > plan.data.salePriceMinor && (
                  <del>
                    {new Intl.NumberFormat("en-BD", {
                      style: "currency",
                      currency: plan.data.currency || "BDT",
                      maximumFractionDigits: 0,
                    }).format(plan.data.originalPriceMinor / 100)}
                  </del>
                )}
              </div>
              <div className="summary-row">
                <span>{bn ? "মেয়াদ" : "Duration"}</span>
                <b>
                  {plan.data.durationDays} {bn ? "দিন" : "days"}
                </b>
              </div>
              {plan.data.discountPercent > 0 && (
                <div className="summary-row">
                  <span>{bn ? "ছাড়" : "Discount"}</span>
                  <b>{Math.round(plan.data.discountPercent)}%</b>
                </div>
              )}
              <Link
                href={`/checkout?planId=${plan.data.id}`}
                className="btn btn-primary btn-block"
              >
                {bn ? "এই প্ল্যান নিন" : "Choose this plan"} <ArrowRight />
              </Link>
            </aside>
          </div>
        )
      )}
    </div>
  );
}
