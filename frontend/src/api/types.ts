// Types mirror the backend contract in specs/001-product-shopping-assistant/contracts/category-model.md
// (section 4 for HTTP shapes). Keep them in step with the backend records.

/** How an attribute's value is stored and shown. Only NUMBER and FLAG can be scored or required. */
export type AttributeKind = 'NUMBER' | 'FLAG' | 'TEXT';

/** A product attribute value. A missing key in `attributes` means the value is not known. */
export type AttributeValue = string | number | boolean;

export interface AttributeDef {
  key: string;
  label: string;
  kind: AttributeKind;
  /** Shown after a NUMBER value, e.g. "h". Absent or null when the attribute has no unit. */
  unit?: string | null;
}

/** A name a shopper can ask for when ranking products, such as "battery". */
export interface Priority {
  key: string;
  label: string;
}

/** A product category as described by GET /api/categories. The first category is the default. */
export interface Category {
  key: string;
  label: string;
  attributes: AttributeDef[];
  priorities: Priority[];
  defaultPriorities: string[];
}

export interface Listing {
  source: string;
  sourceLabel: string;
  sourceProductId: string;
  title: string;
  price: number;
  currency: string;
  retrievedAt: string;
  imageUrl?: string | null;
  productUrl?: string | null;
}

export interface ScoreFactor {
  name: string;
  weightPercent: number;
  score: number;
  explanation: string;
}

export interface ValueScore {
  total: number;
  factors: ScoreFactor[];
  warnings: string[];
}

export interface ScoredProduct {
  id: string;
  category: string;
  brand: string;
  model: string;
  displayName: string;
  /** Only the attributes that have a value. Keys match the category's attribute keys. */
  attributes: Record<string, AttributeValue>;
  bestListing: Listing;
  listings: Listing[];
  reviewCount: number;
  score: ValueScore;
}

export interface SourceStatus {
  name: string;
  label: string;
  status: 'OK' | 'FAILED';
  listingCount: number;
  retrievedAt: string;
  message: string | null;
}

export interface ReviewFlag {
  productIdA: string;
  productIdB: string;
  reason: string;
}

/** How the backend understood a search request. */
export interface SearchQuery {
  text: string;
  /** Lowest acceptable price in INR, or null when the request states none. */
  minBudget: number | null;
  /** Highest acceptable price in INR, or null when the request states none. */
  budget: number | null;
  /** Priority keys, as used by the category's `priorities`. */
  priorities: string[];
  brands: string[];
  category: string;
}

export interface SearchRequest {
  text: string;
  budget?: number;
  category?: string;
}

/** How the request was read and how the summary was written: by the language model, or by the built-in rules. */
export type Understood = 'ai' | 'rules';

/** AI-assisted search: the ordinary search results, plus a short summary and how each part was produced. */
export interface AiSearchResponse {
  search: SearchResponse;
  understoodBy: Understood;
  summary: string;
  summarizedBy: Understood;
  /** False when the server has no language model configured. */
  aiAvailable: boolean;
}

export interface SearchResponse {
  interpreted: SearchQuery;
  results: ScoredProduct[];
  sources: SourceStatus[];
  reviewFlags: ReviewFlag[];
  retrievedAt: string;
  warnings: string[];
}

export interface ThemeInsight {
  theme: string;
  mentions: number;
  positive: number;
  neutral: number;
  negative: number;
  positivePercent: number;
  neutralPercent: number;
  negativePercent: number;
}

export interface ReviewInsights {
  productId: string;
  reviewsAnalysed: number;
  themes: ThemeInsight[];
}

export interface ProductDetails {
  product: ScoredProduct;
  insights: ReviewInsights;
}

export interface Comparison {
  products: ScoredProduct[];
  missingIds: string[];
}

export interface BasketItem {
  productId: string;
  displayName: string;
  price: number;
  currency: string;
  sourceLabel: string;
  score: number;
}

export interface BasketResult {
  status: 'FOUND' | 'NO_MATCH';
  budget: number;
  items: BasketItem[];
  total: number;
  remaining: number;
  tradeOffs: string[];
  /** An attribute key, or "budget", when a requirement or the budget blocked every option. */
  blockingConstraint: string | null;
  suggestion: string | null;
}

/**
 * Requirements keyed by attribute key. A FLAG takes `true` (must be present). A NUMBER takes a
 * minimum value.
 */
export type BasketRequirements = Record<string, boolean | number>;

export interface BasketRequest {
  category?: string;
  budget: number;
  priorities?: string[];
  requirements?: BasketRequirements;
}

/** The search on the page: what was asked and the results shown, so the assistant answers about them. */
export interface AssistantContext {
  query: string;
  category?: string;
  minBudget?: number | null;
  budget?: number | null;
  products: { id: string; name: string; price: number; score?: number }[];
}

export interface AssistantRequest {
  message: string;
  category?: string;
  /** Ids of the products the user selected for comparison (at most three). */
  productIds?: string[];
  context?: AssistantContext;
}

export interface Citation {
  number: number;
  docTitle: string;
  section: string;
  sourcePath: string;
  excerpt: string;
}

/** Server-Sent Events emitted by POST /api/assistant/messages. */
export type AssistantEvent =
  | { event: 'citations'; data: { citations: Citation[] } }
  | { event: 'tool'; data: { tool: string; state: 'started' | 'finished' | 'failed' } }
  | { event: 'token'; data: { text: string } }
  | { event: 'error'; data: { message: string } }
  | { event: 'done'; data: Record<string, never> };

export interface ProblemDetail {
  title?: string;
  status?: number;
  detail?: string;
}
