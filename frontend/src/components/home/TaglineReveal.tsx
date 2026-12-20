'use client';

import React, { useEffect, useRef, useState } from 'react';

interface TaglineRevealProps {
  className?: string;
}

const TAGLINE_WORDS = [
  'الفخامة',
  'الحقيقية',
  'ليست',
  'سعراً',
  'مبالغاً',
  'فيه،',
  'بل',
  'تفاصيل',
  'متقنة',
  'تدوم',
  'لسنوات،',
  'تلفت',
  'الأنظار',
  'وتفرض',
  'هيبتك',
  'اليومية',
  'دون',
  'أن',
  'تنطق',
  'بكلمة',
  'واحدة.',
];

export function TaglineReveal({ className = '' }: TaglineRevealProps) {
  const containerRef = useRef<HTMLDivElement>(null);
  const [revealedCount, setRevealedCount] = useState<number>(0);
  const [prefersReducedMotion, setPrefersReducedMotion] = useState(false);

  useEffect(() => {
    // Check user preference for reduced motion
    const mediaQuery = window.matchMedia('(prefers-reduced-motion: reduce)');
    setPrefersReducedMotion(mediaQuery.matches);

    if (mediaQuery.matches) {
      setRevealedCount(TAGLINE_WORDS.length);
      return;
    }

    const element = containerRef.current;
    if (!element) return;

    let ticking = false;

    const handleScroll = () => {
      if (!ticking) {
        window.requestAnimationFrame(() => {
          if (!element) return;
          const rect = element.getBoundingClientRect();
          const windowHeight = window.innerHeight;

          // Start revealing when container enters middle-lower viewport
          const startTrigger = windowHeight * 0.85;
          const endTrigger = windowHeight * 0.35;

          if (rect.top <= startTrigger && rect.bottom >= endTrigger) {
            const progress = Math.min(
              Math.max((startTrigger - rect.top) / (startTrigger - endTrigger), 0),
              1
            );
            const wordsToReveal = Math.floor(progress * TAGLINE_WORDS.length);
            setRevealedCount((prev) => Math.max(prev, wordsToReveal));
          } else if (rect.top > startTrigger) {
            // Above viewport
            setRevealedCount(0);
          } else if (rect.bottom < endTrigger) {
            // Completely scrolled past
            setRevealedCount(TAGLINE_WORDS.length);
          }

          ticking = false;
        });
        ticking = true;
      }
    };

    window.addEventListener('scroll', handleScroll, { passive: true });
    handleScroll(); // Initial check

    return () => {
      window.removeEventListener('scroll', handleScroll);
    };
  }, []);

  return (
    <section
      ref={containerRef}
      className={`w-full py-16 sm:py-24 px-4 sm:px-6 lg:px-8 border-b border-white/10 bg-[#0E0F11] text-center overflow-hidden ${className}`}
      aria-label="رسالة العلامة التجارية"
    >
      <div className="container mx-auto max-w-4xl space-y-4">
        <div className="inline-flex items-center gap-2 rounded-full border border-[#C5A059]/30 bg-[#C5A059]/10 px-3.5 py-1 text-xs font-semibold text-[#C5A059]">
          <span>معيار VARELLION الأصيل</span>
        </div>

        <h2 className="text-2xl sm:text-3xl md:text-4xl lg:text-5xl font-semibold leading-relaxed tracking-tight text-balance max-w-3xl mx-auto">
          {TAGLINE_WORDS.map((word, index) => {
            const isRevealed = prefersReducedMotion || index <= revealedCount;
            return (
              <span
                key={`${word}-${index}`}
                className="inline-block mx-1 transition-all duration-500 ease-[cubic-bezier(0.22,1,0.36,1)]"
                style={{
                  color: isRevealed ? '#FAF9F6' : 'rgba(250, 249, 246, 0.55)',
                  transform: isRevealed ? 'translateY(0)' : 'translateY(2px)',
                }}
              >
                {word}
              </span>
            );
          })}
        </h2>

        <p className="text-xs sm:text-sm text-[#9CA3AF] max-w-xl mx-auto pt-4 leading-relaxed">
          بنختار لك كل ساعة ومحفظة بعناية لتكمل شياكتك وهيبتك، مع التزامنا الكامل بحق المعاينة والفحص قبل الدفع.
        </p>
      </div>
    </section>
  );
}
