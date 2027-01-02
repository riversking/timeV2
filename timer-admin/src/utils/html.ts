const ALLOWED_TAGS = new Set([
  "P", "BR", "H2", "H3", "H4", "IMG", "A", "UL", "OL", "LI",
  "BLOCKQUOTE", "TABLE", "THEAD", "TBODY", "TR", "TD", "TH", "HR",
  "STRONG", "B", "EM", "I", "SPAN", "DIV", "FIGURE", "FIGCAPTION",
]);

const DROP_TAGS = new Set([
  "SCRIPT", "STYLE", "IFRAME", "OBJECT", "EMBED", "FORM", "INPUT",
  "BUTTON", "SVG", "MATH", "LINK", "META",
]);

const isSafeLink = (value: string) => /^(https?:\/\/|\/|#)/i.test(value.trim());

const isSafeImage = (value: string) => /^(https:\/\/|\/(?!\/))/i.test(value.trim());

const cleanElement = (el: Element) => {
  const tag = el.tagName.toUpperCase();
  if (DROP_TAGS.has(tag)) {
    el.remove();
    return;
  }
  if (!ALLOWED_TAGS.has(tag)) {
    const parent = el.parentNode;
    if (!parent) return;
    while (el.firstChild) {
      parent.insertBefore(el.firstChild, el);
    }
    el.remove();
    cleanChildren(parent);
    return;
  }
  const attrs = Array.from(el.attributes);
  for (const attr of attrs) {
    const name = attr.name.toLowerCase();
    const keep =
      (tag === "A" && (name === "href" || name === "target" || name === "rel")) ||
      (tag === "IMG" && (name === "src" || name === "alt" || name === "loading")) ||
      ((tag === "TD" || tag === "TH") && (name === "colspan" || name === "rowspan"));
    if (!keep) {
      el.removeAttribute(attr.name);
    }
  }
  if (tag === "A") {
    const href = el.getAttribute("href") || "";
    if (!isSafeLink(href)) el.removeAttribute("href");
    el.setAttribute("target", "_blank");
    el.setAttribute("rel", "noopener noreferrer");
  }
  if (tag === "IMG") {
    const src = el.getAttribute("src") || "";
    if (!isSafeImage(src)) el.removeAttribute("src");
    el.setAttribute("loading", "lazy");
  }
  cleanChildren(el);
};

const cleanChildren = (node: Node) => {
  Array.from(node.childNodes).forEach((child) => {
    if (child.nodeType === Node.ELEMENT_NODE) {
      cleanElement(child as Element);
    }
  });
};

/** 新闻正文二次兜底清洗：服务端已做白名单清洗，前端再限制标签/属性与链接协议 */
export function sanitizeHtml(raw?: string | null): string {
  const html = String(raw ?? "");
  if (!html) return "";
  if (typeof DOMParser === "undefined") {
    return html
      .replace(/<script[\s\S]*?<\/script>/gi, "")
      .replace(/<style[\s\S]*?<\/style>/gi, "")
      .replace(/\son\w+\s*=\s*("[^"]*"|'[^']*'|[^\s>]+)/gi, "")
      .replace(/javascript:/gi, "");
  }
  const doc = new DOMParser().parseFromString(html, "text/html");
  cleanChildren(doc.body);
  return doc.body.innerHTML;
}
