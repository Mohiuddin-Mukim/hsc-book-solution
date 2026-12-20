"use client";
import { useEffect } from "react";
import { useAppStore } from "@/store/app-store";
export default function Error({
  error,
  reset,
}: {
  error: Error & { digest?: string };
  reset: () => void;
}) {
  const bn = useAppStore((s) => s.language === "bn");
  useEffect(() => {
    console.error(error);
  }, [error]);
  return (
    <div className="container page-pad">
      <div className="paywall">
        <h1>{bn ? "কিছু একটা সমস্যা হয়েছে" : "Something went wrong"}</h1>
        <p>
          {error.message ||
            (bn
              ? "অপ্রত্যাশিত সমস্যা হয়েছে।"
              : "An unexpected error occurred.")}
        </p>
        <button className="btn btn-primary" onClick={() => reset()}>
          {bn ? "আবার চেষ্টা করুন" : "Try again"}
        </button>
      </div>
    </div>
  );
}
