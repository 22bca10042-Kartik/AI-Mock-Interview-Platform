/** Shared company options for text / coding / video practice. */
export const COMPANIES = [
  { name: "TCS", topTier: false },
  { name: "Infosys", topTier: false },
  { name: "Wipro", topTier: false },
  { name: "Cognizant", topTier: false },
  { name: "Accenture", topTier: false },
  { name: "Capgemini", topTier: false },
  { name: "Flipkart", topTier: false },
  { name: "HCL", topTier: false },
  { name: "Other", topTier: false },
  { name: "Google", topTier: true },
  { name: "Amazon", topTier: true },
  { name: "Microsoft", topTier: true },
  { name: "Meta", topTier: true },
  { name: "Apple", topTier: true },
  { name: "Netflix", topTier: true },
  { name: "Adobe", topTier: true },
  { name: "Uber", topTier: true },
  { name: "LinkedIn", topTier: true },
  { name: "Oracle", topTier: true },
  { name: "Salesforce", topTier: true },
  { name: "NVIDIA", topTier: true },
];

export const FREE_COMPANIES = COMPANIES.filter((c) => !c.topTier).map((c) => c.name);
export const TOP_TIER_COMPANIES = COMPANIES.filter((c) => c.topTier).map((c) => c.name);

export const FREE_TEXT_MAX_QUESTIONS = 3;
export const FREE_CODING_MAX_QUESTIONS = 2;

export function isTopTierCompany(name) {
  if (!name) return false;
  const n = String(name).trim().toLowerCase();
  return TOP_TIER_COMPANIES.some((c) => {
    const t = c.toLowerCase();
    return n === t || n.startsWith(`${t} `) || n.endsWith(` ${t}`) || n.includes(` ${t} `);
  });
}
