import type { Metadata } from "next";
import type { ReactNode } from "react";
import "./globals.css";

export const metadata: Metadata = {
  title: "Cadence Resonance",
  description: "The listening-together server for the Cadence music app.",
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="en">
      <body className="min-h-screen bg-[#0c0b12] text-zinc-100 antialiased">{children}</body>
    </html>
  );
}
