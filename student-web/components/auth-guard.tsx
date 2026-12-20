'use client';
import {useEffect} from 'react';
import {useRouter} from 'next/navigation';
import {useAppStore} from '@/store/app-store';
export function AuthGuard({children}:{children:React.ReactNode}){
  const user=useAppStore(s=>s.user);
  const authReady=useAppStore(s=>s.authReady);
  const router=useRouter();
  useEffect(()=>{if(authReady&&!user)router.replace('/login?next='+encodeURIComponent(location.pathname+location.search));},[user,authReady,router]);
  if(!authReady||!user)return <div className="container page-pad"><div className="skeleton hero-skeleton"/><div className="skeleton card-skeleton"/></div>;
  return <>{children}</>;
}
