const AVATAR_CLASSES = ["a1", "a2", "a3", "a4", "a5", "a6"];

export function initial(name?: string): string {
  const text = (name || "?").trim();
  return text ? text.charAt(0).toUpperCase() : "?";
}

export function avatarClass(seed: string): string {
  let hash = 0;
  for (let i = 0; i < seed.length; i++) {
    hash = (hash * 31 + seed.charCodeAt(i)) >>> 0;
  }
  return AVATAR_CLASSES[hash % AVATAR_CLASSES.length];
}

export const EMOJIS = ["😀","😂","🤣","😊","😍","😎","🤔","😅","😭","😡","👍","👎","🙏","💪","🔥","❤️","🎉","👏","🏀","⚡","✨","🍀","☕","🌙"];
