// Minimal line icon set (24px, 1.6 stroke).
const s = (d, size = 22) =>
  `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${d}</svg>`;

export const icon = {
  closet: (z) => s('<path d="M12 4a2 2 0 1 1 2 2c-1 0-2 .6-2 1.6V8"/><path d="M12 8 3 15.2A1.2 1.2 0 0 0 3.8 17.4h16.4a1.2 1.2 0 0 0 .8-2.2L12 8z"/>', z),
  studio: (z) => s('<rect x="4" y="3" width="16" height="18" rx="3"/><path d="M4 12h16"/><path d="M9 7.5h6M9 16.5h6"/>', z),
  folder: (z) => s('<path d="M3 7.5A2.5 2.5 0 0 1 5.5 5H9l2 2h7.5A2.5 2.5 0 0 1 21 9.5v8a2.5 2.5 0 0 1-2.5 2.5h-13A2.5 2.5 0 0 1 3 17.5z"/>', z),
  bag: (z) => s('<path d="M5 8h14l-1 12H6L5 8z"/><path d="M9 8V6a3 3 0 0 1 6 0v2"/>', z),
  user: (z) => s('<circle cx="12" cy="8" r="4"/><path d="M4 21a8 8 0 0 1 16 0"/>', z),
  plus: (z) => s('<path d="M12 5v14M5 12h14"/>', z),
  back: (z) => s('<path d="M19 12H5M11 18l-6-6 6-6"/>', z),
  close: (z) => s('<path d="M6 6l12 12M18 6 6 18"/>', z),
  heart: (z) => s('<path d="M12 20s-7.5-4.6-7.5-10.2A4.3 4.3 0 0 1 12 7.2a4.3 4.3 0 0 1 7.5 2.6C19.5 15.4 12 20 12 20z"/>', z),
  trash: (z) => s('<path d="M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13"/>', z),
  shuffle: (z) => s('<path d="M16 4h4v4M20 4l-7 7M4 20l6-6M16 20h4v-4M20 20 4 4"/>', z),
  sliders: (z) => s('<path d="M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12M20 18h0"/><circle cx="16" cy="6" r="2"/><circle cx="10" cy="12" r="2"/><circle cx="18" cy="18" r="2"/>', z),
  camera: (z) => s('<path d="M4 8.5A2.5 2.5 0 0 1 6.5 6h1.7l1.3-2h5l1.3 2h1.7A2.5 2.5 0 0 1 20 8.5v9a2.5 2.5 0 0 1-2.5 2.5h-11A2.5 2.5 0 0 1 4 17.5z"/><circle cx="12" cy="13" r="3.5"/>', z),
  image: (z) => s('<rect x="3" y="4" width="18" height="16" rx="3"/><circle cx="9" cy="10" r="2"/><path d="m21 16-5-5-9 9"/>', z),
  flip: (z) => s('<path d="M4 9a8 8 0 0 1 14-3l2 2M20 4v4h-4M20 15a8 8 0 0 1-14 3l-2-2M4 20v-4h4"/>', z),
  timer: (z) => s('<circle cx="12" cy="13" r="8"/><path d="M12 9v4l2.5 2.5M9.5 2h5"/>', z),
  check: (z) => s('<path d="m5 12.5 4.5 4.5L19 7.5"/>', z),
  edit: (z) => s('<path d="M4 20h4L19 9l-4-4L4 16v4z"/>', z),
  dots: (z) => s('<circle cx="5" cy="12" r="1"/><circle cx="12" cy="12" r="1"/><circle cx="19" cy="12" r="1"/>', z),
  left: (z) => s('<path d="m15 18-6-6 6-6"/>', z),
  right: (z) => s('<path d="m9 18 6-6-6-6"/>', z),
  spark: (z) => s('<path d="M12 3v4M12 17v4M3 12h4M17 12h4M6 6l2.5 2.5M15.5 15.5 18 18M6 18l2.5-2.5M15.5 8.5 18 6"/>', z),
  link: (z) => s('<path d="M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1"/><path d="M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1"/>', z),
};
