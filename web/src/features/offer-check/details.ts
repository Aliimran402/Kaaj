// Keep the original words and digits. Showing the source lets the worker correct a bad scan before submission.
const pay = /\b(?:salary|wages?|pay rate|monthly pay|beton|betan|mojuri)\b|বেতন|মজুরি|পারিশ্রমিক/iu;
const cost = /\b(?:fees?|charges?|kit|uniform|deposit|costs?|contribution|khoroch|jamanot|pay us|send|pathan)\b|ফি(?![\p{L}\p{M}])|চার্জ|কিট|ইউনিফর্ম|জামানত|খরচ|পাঠান/iu;
const deadline = /\b(?:deadline|last date|apply by|before joining|by tomorrow|today only|(?:confirm|send|pay) today|ajkei|ajker moddhe)\b|শেষ তারিখ|আজই|আজকের মধ্যে|যোগদানের আগে|কালকের মধ্যে/iu;
const money = /(?:৳|\b(?:tk|bdt)\.?)\s*\p{Nd}|[\p{Nd},]+(?:\s*(?:হাজার|লাখ|hajar|thousand))?\s*(?:টাকা|taka|tk\b)|\p{Nd}{3,}/iu;

export function offerDetails(text: string) {
  const parts = text.split(/[\n।!?;]|,(?!\p{Nd})|(?<!\btk)\.(?!\p{Nd})/iu)
    .map(part => part.trim()).filter(part => part && part.length <= 160);
  return {
    pay: parts.find(p => pay.test(p) && money.test(p)),
    cost: parts.find(p => cost.test(p) && money.test(p)),
    deadline: parts.find(p => deadline.test(p)),
  };
}
