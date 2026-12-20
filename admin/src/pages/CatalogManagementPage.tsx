import { useEffect, useRef, useState } from "react";
import { catalogApi } from "../api/catalog";
import { chapterContentApi, type ContentBlock, type ContentItem } from "../api/chapterContent";
import { Link } from "react-router-dom";

type Item={id:string;code?:string;title?:string;name?:string;publisher?:string;isbn?:string;displayOrder?:number;questionType?:string;status?:string;paperId?:string;subjectId?:string};
type Page<T>={content?:T[];items?:T[]};
const rows=<T,>(x:Page<T>|T[])=>Array.isArray(x)?x:(x.content??x.items??[]);
export default function CatalogManagementPage(){
 const [subjects,setSubjects]=useState<Item[]>([]),[papers,setPapers]=useState<Item[]>([]),[books,setBooks]=useState<Item[]>([]),[chapters,setChapters]=useState<Item[]>([]),[questions,setQuestions]=useState<Item[]>([]);
 const [chapterBlocks,setChapterBlocks]=useState<ContentBlock[]>([]),[selectedBlockId,setSelectedBlockId]=useState("");
 const [subject,setSubject]=useState(""),[paper,setPaper]=useState(""),[chapter,setChapter]=useState("");
 const [bookTitle,setBookTitle]=useState(""),[publisher,setPublisher]=useState(""),[bookId,setBookId]=useState(""),[bookPaper,setBookPaper]=useState(""),[cover,setCover]=useState<File|null>(null),[editionLabel,setEditionLabel]=useState(""),[editionYear,setEditionYear]=useState("");
 const [chapterCode,setChapterCode]=useState(""),[chapterTitle,setChapterTitle]=useState(""),[chapterId,setChapterId]=useState("");
 const [paperCode,setPaperCode]=useState(""),[paperName,setPaperName]=useState(""),[paperNumber,setPaperNumber]=useState(""),[paperCover,setPaperCover]=useState<File|null>(null),[chapterCover,setChapterCover]=useState<File|null>(null);
 const [error,setError]=useState(""),[message,setMessage]=useState("");
 const paperLoadRef=useRef(0), chapterLoadRef=useRef(0), questionLoadRef=useRef(0), bookLoadRef=useRef(0);
 async function loadSubjects(){const x=await catalogApi.subjects();setSubjects(rows(x as Page<Item>));}
 async function loadPapers(s:string){
   const request=++paperLoadRef.current;
   if(!s){setPapers([]);return;}
   const x=await catalogApi.papers(s);
   if(request===paperLoadRef.current)setPapers(rows(x as Page<Item>));
 }
 async function loadBooks(s=subject){
   const request=++bookLoadRef.current;
   if(!s){setBooks([]);return;}
   const x=await catalogApi.books(s);
   if(request===bookLoadRef.current)setBooks(rows(x as Page<Item>));
 }
 async function loadChapters(p=paper){
   const request=++chapterLoadRef.current;
   if(!p){setChapters([]);return;}
   const x=await catalogApi.chapters(p);
   if(request===chapterLoadRef.current)setChapters(rows(x as Page<Item>));
 }
 async function loadQuestions(c=chapter){
   const request=++questionLoadRef.current;
   if(!c){setQuestions([]);setChapterBlocks([]);setSelectedBlockId("");return;}
   const [x,tree]=await Promise.all([catalogApi.questions(c),chapterContentApi.tree(c)]);
   if(request===questionLoadRef.current){
     setQuestions(rows(x as Page<Item>));
     setChapterBlocks(tree.blocks??[]);
     setSelectedBlockId("");
   }
 }
 function flattenQuestionItems(items:ContentItem[]):ContentItem[]{
   return items.flatMap(item=>[
     ...(item.nodeType==="QUESTION"&&item.questionId?[item]:[]),
     ...flattenQuestionItems(item.children??[])
   ]);
 }
 function selectSubject(value:string){
   paperLoadRef.current++;chapterLoadRef.current++;questionLoadRef.current++;bookLoadRef.current++;
   setSubject(value);setPaper("");setChapter("");setChapterId("");setChapterCode("");setChapterTitle("");
   setPapers([]);setBooks([]);setChapters([]);setQuestions([]);setChapterBlocks([]);setSelectedBlockId("");setBookPaper("");setBookId("");
   if(value){
     void loadPapers(value).catch(e=>setError(e instanceof Error?e.message:String(e)));
     void loadBooks(value).catch(e=>setError(e instanceof Error?e.message:String(e)));
   }
 }
 function selectPaper(value:string){
   chapterLoadRef.current++;questionLoadRef.current++;
   setPaper(value);setChapter("");setChapterId("");setChapterCode("");setChapterTitle("");
   setChapters([]);setQuestions([]);setChapterBlocks([]);setSelectedBlockId("");
   if(value)void loadChapters(value).catch(e=>setError(e instanceof Error?e.message:String(e)));
 }
 useEffect(()=>{void loadSubjects().catch(e=>setError(e.message));},[]);
 async function run(fn:()=>Promise<unknown>,success:string){try{setError("");await fn();setMessage(success);}catch(e){setError(e instanceof Error?e.message:String(e));}}
 return <div className="catalog-management"><header className="page-head"><div><span className="eyebrow">CONTENT OPERATIONS</span><h1>Catalog & Content Management</h1><p>Manage books, chapters and question lifecycle without destructive database deletes.</p></div><Link className="primary" to="/review">Open review queue</Link></header>
 {error&&<div className="error-banner">{error}</div>}{message&&<div className="notice">{message}</div>}
 <section className="panel"><h2>Book management</h2><div className="filters"><label>Subject<select value={subject} onChange={e=>selectSubject(e.target.value)}><option value="">Choose subject</option>{subjects.map(s=><option key={s.id} value={s.id}>{s.code} — {s.name}</option>)}</select></label></div>
 <div className="row"><select value={bookPaper} onChange={e=>setBookPaper(e.target.value)}><option value="">Subject-wide / no paper</option>{papers.map(p=><option key={p.id} value={p.id}>{p.name}</option>)}</select><input placeholder="Book title" value={bookTitle} onChange={e=>setBookTitle(e.target.value)}/><input placeholder="Publisher / author" value={publisher} onChange={e=>setPublisher(e.target.value)}/><input placeholder="Edition label (optional)" value={editionLabel} onChange={e=>setEditionLabel(e.target.value)}/><input type="number" placeholder="Edition year" value={editionYear} onChange={e=>setEditionYear(e.target.value)}/><button disabled={!subject||!bookTitle.trim()} onClick={()=>void run(async()=>{const x=await catalogApi.createBook({subjectId:subject,paperId:bookPaper||null,title:bookTitle,publisher});setBookId(x.id);if(editionLabel.trim())await catalogApi.createEdition(x.id,{editionLabel:editionLabel.trim(),publicationYear:editionYear?Number(editionYear):null});setBookTitle("");setPublisher("");setBookPaper("");setEditionLabel("");setEditionYear("");await loadBooks();},"Book and optional edition created. Select it below to upload its cover.")}>Add book</button></div>
 {books.map(b=><div className="table-row" key={b.id}><span>{b.title}</span><span>{b.publisher??"—"}</span><span><button className="ghost" onClick={()=>{setBookId(b.id);setBookTitle(b.title??"");setPublisher(b.publisher??"");setBookPaper(b.paperId??"");}}>Edit</button> <button className="ghost" onClick={()=>void run(async()=>{if(confirm("Archive this book? It will be hidden from students but preserved for existing orders and audit.")){await catalogApi.archiveBook(b.id);await loadBooks();}},"Book archived.")}>Archive</button></span></div>)}
 {bookId&&<div className="row"><input type="file" accept="image/jpeg,image/png,image/webp" onChange={e=>setCover(e.target.files?.[0]??null)}/><button disabled={!cover} onClick={()=>void run(async()=>{await catalogApi.uploadBookCover(bookId,cover!);setCover(null);},"Book cover uploaded.")}>Upload selected book cover</button><button className="ghost" disabled={!bookTitle.trim()} onClick={()=>void run(async()=>{await catalogApi.updateBook(bookId,{subjectId:subject,paperId:bookPaper||null,title:bookTitle,publisher});await loadBooks();},"Book details updated.")}>Save book edits</button></div>}
 </section>
 <section className="panel"><h2>Paper management</h2><div className="row"><input placeholder="Paper code (e.g. 1ST)" value={paperCode} onChange={e=>setPaperCode(e.target.value)}/><input placeholder="Paper name" value={paperName} onChange={e=>setPaperName(e.target.value)}/><input type="number" placeholder="Paper number" value={paperNumber} onChange={e=>setPaperNumber(e.target.value)}/><button disabled={!subject||!paperCode.trim()||!paperName.trim()} onClick={()=>void run(async()=>{await catalogApi.createPaper({subjectId:subject,code:paperCode,name:paperName,paperNumber:paperNumber?Number(paperNumber):null,displayOrder:papers.length});setPaperCode("");setPaperName("");setPaperNumber("");await loadPapers(subject);},"Paper created.")}>Add paper</button></div><label>Selected paper cover <input type="file" accept="image/jpeg,image/png,image/webp" onChange={e=>setPaperCover(e.target.files?.[0]??null)}/></label><button disabled={!paper||!paperCover} onClick={()=>void run(async()=>{await catalogApi.uploadPaperCover(paper,paperCover!);setPaperCover(null);},"Paper cover uploaded.")}>Upload paper cover</button></section>
 <section className="panel"><h2>Chapter management</h2><div className="filters"><label>Subject<select value={subject} onChange={e=>selectSubject(e.target.value)}><option value="">Choose subject</option>{subjects.map(s=><option key={s.id} value={s.id}>{s.name}</option>)}</select></label><label>Paper<select value={paper} onChange={e=>selectPaper(e.target.value)}><option value="">Choose paper</option>{papers.map(p=><option key={p.id} value={p.id}>{p.name}</option>)}</select></label></div>
 <div className="row"><input placeholder="Chapter code" value={chapterCode} onChange={e=>setChapterCode(e.target.value)}/><input placeholder="Chapter title" value={chapterTitle} onChange={e=>setChapterTitle(e.target.value)}/><button disabled={!paper||!chapterCode.trim()||!chapterTitle.trim()} onClick={()=>void run(async()=>{const created=await catalogApi.createChapter({paperId:paper,code:chapterCode,title:chapterTitle,displayOrder:chapters.length});setChapterId(created.id);setChapterCode("");setChapterTitle("");await loadChapters(paper);},"Chapter created.")}>Add chapter</button></div>
 {chapters.map(c=><div className="table-row" key={c.id}><span>{c.code} — {c.title}</span><span><Link className="ghost" to={`/chapters/${c.id}/builder`}>Open Content Builder</Link> <button className="ghost" onClick={()=>{setChapterId(c.id);setChapterCode(c.code??"");setChapterTitle(c.title??"");}}>Edit</button> <button className="ghost" onClick={()=>void run(async()=>{if(confirm("Archive this chapter? Existing content and entitlements will be preserved.")){await catalogApi.archiveChapter(c.id);await loadChapters(paper);}},"Chapter archived.")}>Archive</button></span></div>)}
 {chapterId&&<><div className="row"><button onClick={()=>void run(async()=>{await catalogApi.updateChapter(chapterId,{paperId:paper,code:chapterCode,title:chapterTitle,displayOrder:Math.max(0,chapters.findIndex(x=>x.id===chapterId))});await loadChapters(paper);},"Chapter updated.")}>Save chapter edits</button></div><div className="row"><input type="file" accept="image/jpeg,image/png,image/webp" onChange={e=>setChapterCover(e.target.files?.[0]??null)}/><button disabled={!chapterCover} onClick={()=>void run(async()=>{await catalogApi.uploadChapterCover(chapterId,chapterCover!);setChapterCover(null);},"Chapter cover uploaded.")}>Upload chapter cover</button></div></>}
 </section>
 <section className="panel"><h2>Question lifecycle</h2><label>Chapter<select value={chapter} onChange={e=>{questionLoadRef.current++;setChapter(e.target.value);setQuestions([]);setChapterBlocks([]);setSelectedBlockId("");void loadQuestions(e.target.value).catch(x=>setError(x instanceof Error?x.message:String(x)));}}><option value="">Choose chapter</option>{chapters.map(c=><option key={c.id} value={c.id}>{c.code} — {c.title}</option>)}</select></label>
 {chapterBlocks.length>0&&!selectedBlockId&&chapterBlocks.map(b=><div className="table-row" key={b.id}><span>{b.numberLabel?`${b.numberLabel} · `:""}{b.title||b.blockType} · {b.items.length} root items</span><button className="ghost" onClick={()=>setSelectedBlockId(b.id)}>View questions</button></div>)}
 {selectedBlockId&&(()=>{const b=chapterBlocks.find(x=>x.id===selectedBlockId);if(!b)return null;return <><div className="table-row"><strong>{b.numberLabel?`${b.numberLabel} · `:""}{b.title||b.blockType}</strong><button className="ghost" onClick={()=>setSelectedBlockId("")}>All blocks</button></div>{flattenQuestionItems(b.items).map(item=>{const q=questions.find(x=>x.id===item.questionId);return <div className="table-row" key={item.id}><span>{item.numberLabel?`${item.numberLabel} · `:""}{q?.questionType??"Question"} · {q?.status??"In block"} · {item.questionId?.slice(0,8)}</span><span><Link to={`/questions/${item.questionId}`}>Edit</Link> <button className="ghost" onClick={()=>void run(async()=>{if(confirm("Archive this question? Published version remains in audit history.")){await catalogApi.archiveQuestion(item.questionId!);await loadQuestions();}},"Question archived.")}>Archive</button></span></div>})}</>;})()}
 {!chapterBlocks.length&&questions.map(q=><div className="table-row" key={q.id}><span>{q.questionType} · {q.status} · {q.id.slice(0,8)}</span><span><Link to={`/questions/${q.id}`}>Edit</Link> <button className="ghost" onClick={()=>void run(async()=>{if(confirm("Archive this question? Published version remains in audit history.")){await catalogApi.archiveQuestion(q.id);await loadQuestions();}},"Question archived.")}>Archive</button></span></div>)}
 <p className="muted">Select a block first to see its questions in textbook sequence. Chapters without published blocks keep the legacy flat list. Review Queue handles lifecycle transitions and reviewer comments; archive preserves history.</p></section>
 </div>;
}
