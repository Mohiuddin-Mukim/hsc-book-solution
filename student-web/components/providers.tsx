'use client';
import {QueryClient,QueryClientProvider} from '@tanstack/react-query';
import {ThemeProvider} from 'next-themes';
import {useEffect,useState} from 'react';
import {useAppStore} from '@/store/app-store';
import {restoreSession,setToken} from '@/lib/api';
import type {AuthMe} from '@/lib/contracts';
import {LanguageSync} from './language-sync';
import {AnalyticsTracker} from './analytics-tracker';
export function Providers({children}:{children:React.ReactNode}){
  const [client]=useState(()=>new QueryClient({defaultOptions:{queries:{staleTime:30_000,retry:1,refetchOnWindowFocus:false}}}));
  useEffect(()=>{
    let active=true;
    const onUnauthorized=()=>{useAppStore.getState().clear();useAppStore.getState().setAuthReady(true);};
    window.addEventListener('hsc:unauthorized',onUnauthorized);
    (async()=>{
      try{
        await useAppStore.persist.rehydrate();
        const me=await restoreSession<AuthMe>();
        if(!active)return;
        useAppStore.getState().setUser({userId:me.userId,email:me.email,displayName:me.displayName,roles:me.roles||[],permissions:me.permissions||[],preferredVersion:me.preferredVersion});
      }catch{
        if(!active)return;
        setToken(null);
        useAppStore.getState().clear();
      }finally{
        if(active){useAppStore.getState().setHydrated(true);useAppStore.getState().setAuthReady(true);}
      }
    })();
    return()=>{active=false;window.removeEventListener('hsc:unauthorized',onUnauthorized);};
  },[]);
  return <ThemeProvider attribute="class" defaultTheme="system" enableSystem disableTransitionOnChange={false}><QueryClientProvider client={client}><LanguageSync/><AnalyticsTracker/>{children}</QueryClientProvider></ThemeProvider>;
}
