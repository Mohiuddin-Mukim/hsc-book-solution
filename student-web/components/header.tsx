"use client";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useTheme } from "next-themes";
import { Sun, Moon, Globe, Menu, X, UserRound, LogOut, Search, ReceiptText, X as CloseIcon } from "lucide-react";
import { useMemo, useState, useEffect } from "react";
import { useQuery } from "@tanstack/react-query";
import { Brand } from "./brand";
import { useAppStore } from "@/store/app-store";
import { api, setToken } from "@/lib/api";
import type { Transaction, Profile } from "@/lib/contracts";
import { ProfileAvatar } from "./profile-avatar";

function paymentStatusLabel(status:string,bn:boolean){
  const value=String(status||'UNKNOWN').toUpperCase();
  const labels:Record<string,[string,string]>={APPROVED:['Approved','অনুমোদিত'],PAID:['Paid','পরিশোধিত'],SUCCESS:['Successful','সফল'],PENDING:['Pending','অপেক্ষমাণ'],SUBMITTED:['Submitted','জমা হয়েছে'],FAILED:['Failed','ব্যর্থ'],REJECTED:['Rejected','বাতিল'],CANCELLED:['Cancelled','বাতিল'],EXPIRED:['Expired','মেয়াদোত্তীর্ণ']};
  const pair=labels[value]||[value.replace(/_/g,' '),value.replace(/_/g,' ')];
  return bn?pair[1]:pair[0];
}
export function Header() {
  const { resolvedTheme, setTheme } = useTheme();
  const { user, language, setLanguage, clear, authReady } = useAppStore();
  const [open, setOpen] = useState(false);
  const [mounted, setMounted] = useState(false);
  const [paymentOpen,setPaymentOpen]=useState(false);
  const path = usePathname();
  const router = useRouter();
  const bn = mounted ? language === "bn" : true;
  const profile=useQuery({queryKey:["header-profile"],queryFn:()=>api<Profile>("/student/profile"),enabled:authReady&&!!user,retry:false,staleTime:60_000});
  const transactions=useQuery({queryKey:['header-last-payment'],queryFn:()=>api<Transaction[]>('/student/transactions'),enabled:authReady&&!!user&&paymentOpen,retry:false,staleTime:15_000});
  const latest=useMemo(()=>{
    const rows=transactions.data||[];
    return [...rows].sort((a,b)=>new Date(b.appliedAt||b.reviewedAt||0).getTime()-new Date(a.appliedAt||a.reviewedAt||0).getTime())[0];
  },[transactions.data]);
  useEffect(() => { setMounted(true); }, []);
  const nav = [["/", "Home", "হোম"],["/library", "Library", "লাইব্রেরি"],["/plans", "Plans", "প্ল্যান"],["/bookmarks", "Bookmarks", "বুকমার্ক"]];
  async function logout() {
    try { await api("/auth/logout", { method: "POST" }); } catch {}
    setToken(null);clear();
    router.push("/");
  }
  return <>
    <header className="site-header">
      <div className="container header-inner">
        <Brand />
        <nav className="desktop-nav">{nav.map(([href, en, bnLabel]) => <Link key={href} href={href} className={path === href ? "active" : ""}>{bn ? bnLabel : en}</Link>)}</nav>
        <div className="header-actions">
          <button className="icon-btn" aria-label={bn ? "সার্চ" : "Search"} onClick={() => router.push("/search")}><Search size={18} /></button>
          <button className="icon-btn" aria-label={bn ? "ভাষা পরিবর্তন" : "Switch language"} onClick={() => setLanguage(bn ? "en" : "bn")}><Globe size={17} /><span>{bn ? "EN" : "বাং"}</span></button>
          <button className="icon-btn" aria-label={bn ? "থিম পরিবর্তন" : "Toggle theme"} onClick={() => setTheme(resolvedTheme === "dark" ? "light" : "dark")}>{!mounted ? <span style={{ width: 18, height: 18, display: "inline-block" }} /> : resolvedTheme === "dark" ? <Sun size={18} /> : <Moon size={18} />}</button>
          {mounted && authReady && user ? <>
            <button className="last-payment-trigger" onClick={()=>setPaymentOpen(true)}><ReceiptText size={16}/><span>{bn?'সর্বশেষ পেমেন্ট':'Last Payment Status'}</span></button>
            <Link className="profile-chip" href="/profile"><ProfileAvatar hasAvatar={!!profile.data?.avatarUrl} version={profile.data?.avatarUrl} onUploaded={()=>profile.refetch()} editable={false} size={34}/><span>{user.displayName || user.email}</span></Link>
            <button className="icon-btn" onClick={logout} title={bn ? "লগআউট" : "Sign out"}><LogOut size={18} /></button>
          </> : <Link className="btn btn-primary btn-sm" href="/login">{bn ? "লগইন" : "Sign in"}</Link>}
          <button className="icon-btn mobile-menu-btn" onClick={() => setOpen(!open)} aria-label={bn ? "মেনু" : "Menu"}>{open ? <X /> : <Menu />}</button>
        </div>
      </div>
      {open && <div className="mobile-menu">
        {nav.map(([href, en, bnLabel]) => <Link onClick={() => setOpen(false)} key={href} href={href}>{bn ? bnLabel : en}</Link>)}
        {mounted && authReady && user && <><Link onClick={() => setOpen(false)} href="/profile">{bn ? "প্রোফাইল" : "Profile"}</Link><button className="mobile-payment-link" onClick={()=>{setOpen(false);setPaymentOpen(true);}}><ReceiptText size={16}/>{bn?'সর্বশেষ পেমেন্ট':'Last Payment Status'}</button></>}
      </div>}
    </header>
    {paymentOpen&&<div className="payment-modal-backdrop" role="presentation" onMouseDown={e=>{if(e.target===e.currentTarget)setPaymentOpen(false);}}>
      <section className="payment-modal" role="dialog" aria-modal="true" aria-labelledby="last-payment-title">
        <div className="panel-heading"><div><span className="eyebrow">{bn?'লেনদেনের সারাংশ':'TRANSACTION SUMMARY'}</span><h2 id="last-payment-title">{bn?'সর্বশেষ পেমেন্ট স্ট্যাটাস':'Last Payment Status'}</h2></div><button className="icon-btn" onClick={()=>setPaymentOpen(false)} aria-label={bn?'বন্ধ করুন':'Close'}><CloseIcon size={19}/></button></div>
        {transactions.isLoading?<div className="skeleton card-skeleton"/>:transactions.isError?<p className="error-text">{bn?'পেমেন্টের তথ্য লোড করা যায়নি। পরে আবার চেষ্টা করুন।':'Unable to load payment details. Please try again.'}</p>:!latest?<div className="empty-state"><p>{bn?'এখনো কোনো পেমেন্ট রেকর্ড নেই।':'No payment record found yet.'}</p><Link href="/plans" className="btn btn-primary" onClick={()=>setPaymentOpen(false)}>{bn?'প্ল্যান দেখুন':'Browse plans'}</Link></div>:<>
          <div className="last-payment-card">
            <div className="last-payment-top"><div><small>{bn?'প্ল্যান':'Plan'}</small><h3>{latest.planName||'—'}</h3></div><span className={`payment-status status-${String(latest.status||'').toLowerCase()}`}>{paymentStatusLabel(latest.status,bn)}</span></div>
            <div className="last-payment-amount">{new Intl.NumberFormat(bn?'bn-BD':'en-BD',{style:'currency',currency:latest.currency||'BDT',maximumFractionDigits:2}).format((latest.amountMinor||0)/100)}</div>
            <div className="last-payment-grid"><div><small>{bn?'রেফারেন্স':'Reference'}</small><b>{latest.referenceCode||latest.transactionId||latest.id}</b></div><div><small>{bn?'পেমেন্ট পদ্ধতি':'Payment method'}</small><b>{latest.paymentMethod||latest.source||'—'}</b></div><div><small>{bn?'জমা দেওয়ার তারিখ':'Submitted'}</small><b>{latest.appliedAt?new Date(latest.appliedAt).toLocaleString(bn?'bn-BD':'en-BD'):'—'}</b></div><div><small>{bn?'অ্যাক্সেস স্ট্যাটাস':'Access status'}</small><b>{latest.entitlementStatus||'—'}</b></div></div>
            {(latest.rejectionReason||latest.adminMessage)&&<div className="last-payment-note"><b>{bn?'অ্যাডমিনের বার্তা':'Admin message'}</b><p>{latest.adminMessage||latest.rejectionReason}</p></div>}
          </div>
          <div className="payment-modal-actions"><Link href="/transactions" className="btn btn-primary" onClick={()=>setPaymentOpen(false)}>{bn?'সম্পূর্ণ লেনদেনের ইতিহাস':'Full transaction history'}</Link></div>
        </>}
      </section>
    </div>}
  </>;
}
