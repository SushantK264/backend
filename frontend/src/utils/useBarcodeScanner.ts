import { useEffect, useRef } from 'react';

interface UseBarcodeScannerOptions {
  enabled: boolean;
  onScan: (code: string) => void;
  minLength?: number;
  maxGapMs?: number;
}

/**
 * Captures USB HID keyboard-wedge barcode/QR scans (e.g. Zebra DS2278 wired/wireless)
 * even when focus is on checkboxes, buttons, or the page background.
 * Leaves normal text/number/search inputs free so manual typing works natively.
 */
export function useBarcodeScanner({
  enabled,
  onScan,
  minLength = 3,
  maxGapMs = 350,
}: UseBarcodeScannerOptions): void {
  const onScanRef = useRef(onScan);
  onScanRef.current = onScan;

  useEffect(() => {
    if (!enabled) return;

    let buffer = '';
    let lastKeyTime = 0;

    const resetIfStale = (now: number) => {
      if (now - lastKeyTime > maxGapMs) {
        buffer = '';
      }
      lastKeyTime = now;
    };

    const handleKeyDown = (e: KeyboardEvent) => {
      const target = e.target as HTMLElement | null;
      const tag = target?.tagName?.toLowerCase() || '';

      if (tag === 'textarea' || tag === 'select' || target?.isContentEditable) {
        return;
      }
      if (tag === 'input') {
        const inputType = ((target as HTMLInputElement).type || 'text').toLowerCase();
        // Allow capture when focus sits on a checkbox/radio/button, not inside text fields
        if (inputType !== 'checkbox' && inputType !== 'radio' && inputType !== 'button' && inputType !== 'submit') {
          return;
        }
      }

      if (e.ctrlKey || e.altKey || e.metaKey) return;

      const now = Date.now();
      resetIfStale(now);

      if (e.key === 'Enter' || e.key === 'Tab') {
        const code = buffer.trim();
        buffer = '';
        if (code.length >= minLength) {
          e.preventDefault();
          e.stopPropagation();
          onScanRef.current(code);
        }
        return;
      }

      if (e.key.length === 1) {
        buffer += e.key;
      }
    };

    window.addEventListener('keydown', handleKeyDown, true);
    return () => window.removeEventListener('keydown', handleKeyDown, true);
  }, [enabled, minLength, maxGapMs]);
}
