import type {
  Chapter,
  MediaAsset,
  Page,
  QuestionDetail,
  QuestionPreview,
  Subject,
  Paper,
  Book,
} from "./types";
export type AuthLoginRequest = { email: string; password: string };
export type AuthLoginResponse = {
  accessToken: string;
  refreshToken?: string | null;
  expiresAt: string;
  userId: string;
  email: string;
  roles: string[];
  permissions: string[];
  preferredVersion: string;
};
export type AuthMe = {
  userId: string;
  email: string;
  displayName: string;
  roles: string[];
  permissions: string[];
  preferredVersion: string;
};
export type RegisterRequest = {
  email: string;
  password: string;
  displayName: string;
  preferredVersion: "BANGLA_VERSION" | "ENGLISH_VERSION";
};
export type RegisterResponse = {
  userId: string;
  email: string;
  displayName: string;
  status: string;
  role: string;
  preferredVersion: string;
};
export type PasswordOtpRequest = { email: string };
export type PasswordOtpResponse = {
  challengeId: string;
  message: string;
  resendAfterSeconds: number;
};
export type PasswordOtpVerify = { challengeId: string; otp: string };
export type PasswordOtpVerified = {
  resetToken: string;
  resetTokenExpiresInSeconds: number;
};
export type PasswordResetRequest = { resetToken: string; newPassword: string };
export type CheckoutRequest = { planId: string; idempotencyKey: string };
export type CheckoutResponse = {
  orderId: string;
  orderCode: string;
  amountMinor: number;
  currency: string;
  status: string;
  provider: string;
  checkoutUrl: string | null;
  providerTransactionId: string | null;
  alreadyPurchased: boolean;
};
export type PaymentStatus = {
  orderId: string;
  orderCode: string;
  status: string;
  amountMinor: number;
  currency: string;
  provider: string;
  providerTransactionId: string | null;
  entitlementStatus: string;
};
export type Order = {
  id: string;
  orderCode: string;
  status: string;
  amountMinor: number;
  currency: string;
  planName: string;
  createdAt: string;
  provider: string;
  paymentMethod: string;
  senderMobile: string;
  transactionId: string;
  paidAt: string;
  entitlementStatus: string;
  expiresAt: string;
  source: string;
  referenceCode: string;
};
export type Transaction = {
  id: string;
  referenceCode: string;
  planName: string;
  amountMinor: number;
  currency: string;
  status: string;
  paymentMethod: string;
  senderMobile?: string;
  transactionId: string;
  appliedAt: string;
  reviewedAt: string;
  rejectionReason: string;
  adminMessage?: string;
  entitlementStatus: string;
  expiresAt: string;
  source: string;
};
export type ManualPortalCreate = { portalUrl: string; expiresAt: string };
export type ManualPortal = {
  referenceCode: string;
  status: string;
  planName: string;
  expectedAmountMinor: number;
  currency: string;
  durationDays: number;
  accessStatus: string;
  expiresAt: string;
  senderMobile: string;
  transactionId: string;
  appliedAt: string;
  reviewedAt: string;
  rejectionReason: string;
  adminMessage: string;
  supportWhatsappUrl: string;
  channels: {
    id: string;
    method: string;
    accountNumber: string;
    paymentType: string;
    instruction: string;
    active: boolean;
    sortOrder: number;
  }[];
};
export type ProfileBookmark = {
  id: string;
  questionId: string;
  title: string;
  subject: string;
  chapter: string;
  chapterCode?: string;
  chapterTitle?: string;
  questionType: string;
  difficulty: string;
  note?: string;
  sourceLabel?: string;
  sourceYear?: number | null;
  createdAt: string;
  updatedAt: string;
};
export type Profile = {
  id: string;
  email: string;
  displayName: string;
  phone: string;
  bio: string;
  avatarUrl: string;
  status: string;
  preferredVersion: string;
  createdAt: string;
  activePlan: string;
  planStatus: string;
  planExpiresAt: string;
  recentBookmarks: ProfileBookmark[];
  transactions: Transaction[];
  security: {
    emailVerified: boolean;
    activeDevices: number;
    lastDeviceSeenAt: string;
  };
};
export type Device = {
  id: string;
  deviceName: string;
  platform: string;
  appVersion: string;
  status: string;
  firstRegisteredAt: string;
  lastSeenAt: string;
  current: boolean;
};
export type SearchResult = QuestionPreview & {
  externalId: string;
  subjectId: string;
  subjectCode: string;
  subjectName: string;
  paperId: string;
  paperCode: string;
  paperName: string;
  languageCode: string;
  versionId: string;
  relevanceScore: number;
};
export type CatalogContracts = {
  subjects: Page<Subject>;
  papers: Page<Paper>;
  books: Page<Book>;
  chapters: Page<Chapter>;
  questions: Page<QuestionPreview>;
  question: QuestionDetail;
  search: Page<SearchResult>;
  media: MediaAsset;
};