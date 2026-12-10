export interface UserSummary {
  id: string;
  email: string;
  fullName: string;
  mobile?: string;
  role: "OWNER" | "MEMBER";
  status: "ACTIVE" | "DISABLED";
  createdAt: string;
}

export interface PersonalDetails {
  id: string;
  userId: string;
  fullName: string;
  email: string;
  mobile?: string;
  alternatePhone?: string;
  dateOfBirth?: string;
  gender?: string;
  currentCity?: string;
  preferredLocations?: string;
  address?: string;
  linkedinUrl?: string;
  githubUrl?: string;
  portfolioUrl?: string;
  currentCtc?: string;
  expectedCtc?: string;
  noticePeriod?: string;
  totalExperienceMonths?: number;
  nationality?: string;
  customFieldsJson?: string;
}

export interface UserPhoto {
  id: string;
  originalFilename: string;
  originalContentType: string;
  originalSizeBytes: number;
  originalWidth?: number;
  originalHeight?: number;
  optimizedSizeBytes?: number;
  optimizedWidth?: number;
  optimizedHeight?: number;
  checksumSha256: string;
  active: boolean;
  createdAt: string;
}

export interface EducationRecord {
  id: string;
  qualification: string;
  institution: string;
  boardOrUniversity?: string;
  fieldOfStudy?: string;
  startYear?: number;
  passingYear?: number;
  gradeType: string;
  marksValue: string;
  location?: string;
  achievements?: string;
}

export interface ExperienceRecord {
  id: string;
  recordType: "EMPLOYMENT" | "INTERNSHIP" | "TRAINING" | "ACADEMIC_PROJECT";
  organization: string;
  designationOrRole: string;
  location?: string;
  startDate?: string;
  endDate?: string;
  currentlyWorking: boolean;
  responsibilities?: string;
  technologies?: string;
  projectUrl?: string;
}

export interface ProfileSkill {
  id?: string;
  skillName: string;
  proficiency?: string;
  yearsOfExperience?: number;
}

export interface ProfileProject {
  id?: string;
  title: string;
  role?: string;
  description?: string;
  technologies?: string;
  projectUrl?: string;
  highlights?: string;
}

export interface ProfileExperience {
  id?: string;
  recordType: "EMPLOYMENT" | "INTERNSHIP" | "TRAINING" | "ACADEMIC_PROJECT";
  organization: string;
  designationOrRole: string;
  location?: string;
  startDate?: string;
  endDate?: string;
  currentlyWorking: boolean;
  responsibilities?: string;
  technologies?: string;
  projectUrl?: string;
}

export interface ProfessionalProfile {
  id: string;
  profileName: string;
  roleType: string;
  experienceCategory: "FRESHER" | "EXPERIENCED";
  headline?: string;
  summary?: string;
  responsibilities?: string;
  certifications?: string;
  preferredLocations?: string;
  expectedSalary?: string;
  workModePreference?: string;
  contactEmail?: string;
  preferredSenderEmailAccountId?: string;
  linkedinUrl?: string;
  githubUrl?: string;
  portfolioUrl?: string;
  currentCtc?: string;
  noticePeriod?: string;
  totalExperienceMonths?: number;
  status: "ACTIVE" | "ARCHIVED";
  defaultProfile: boolean;
  skills: ProfileSkill[];
  projects: ProfileProject[];
  experiences: ProfileExperience[];
  documentIds: string[];
  updatedAt: string;
}

export interface JarvisDocument {
  id: string;
  originalFilename: string;
  documentType: string;
  contentType: string;
  sizeBytes: number;
  checksumSha256: string;
  versionNumber: number;
  parentDocumentId?: string;
  notes?: string;
  archived: boolean;
  createdAt: string;
}

export interface DocumentVariant {
  id: string;
  sourceDocumentId: string;
  applicationId?: string;
  generatedFilename: string;
  contentType: string;
  sizeBytes: number;
  checksumSha256: string;
  targetMaxSizeKb?: number;
  compressionApplied: boolean;
  readabilityVerified: boolean;
  processingStatus: string;
  processingNotes?: string;
  createdAt: string;
}

export interface JobRecord {
  id: string;
  sourceType: string;
  sourceUrl?: string;
  rawText?: string;
  screenshotStorageKey?: string;
  companyName?: string;
  jobTitle?: string;
  location?: string;
  workMode?: string;
  skillsRequired?: string;
  experienceRequired?: string;
  salaryRange?: string;
  jobDescription?: string;
  hrName?: string;
  hrMobile?: string;
  hrEmail?: string;
  applicationUrl?: string;
  aiExtracted: boolean;
  extractionProvider?: string;
  extractionWarnings?: string;
  createdAt: string;
}

export interface ProfileRecommendation {
  profileId: string;
  profileName: string;
  experienceCategory: string;
  matchScore: number;
  matchedSkills: string[];
  missingSkills: string[];
  explanation: string;
}

export interface ConnectedEmailAccount {
  id: string;
  provider: "GMAIL_OAUTH" | "SMTP";
  emailAddress: string;
  displayName?: string;
  smtpHost?: string;
  smtpPort?: number;
  scopes?: string;
  status: string;
  imapHost?: string;
  imapPort?: number;
  replyWatchEnabled?: boolean;
  lastInboxSyncAt?: string;
  lastInboxSyncError?: string;
  createdAt: string;
}

export interface ApplicationRecord {
  id: string;
  jobId?: string;
  profileId?: string;
  profileNameSnapshot?: string;
  resumeDocumentId?: string;
  submittedDocumentVariantId?: string;
  submittedFilename?: string;
  additionalDocumentIds?: string;
  companyName: string;
  jobTitle: string;
  jobDescriptionSnapshot?: string;
  sourceType?: string;
  sourceUrl?: string;
  careerUrl?: string;
  hrName?: string;
  hrMobile?: string;
  hrEmail?: string;
  applicationMethod: "EMAIL" | "WHATSAPP" | "CAREER_WEBSITE" | "GOOGLE_FORM" | "OTHER";
  senderEmailAccountId?: string;
  senderEmailSnapshot?: string;
  status: "DRAFT" | "READY_FOR_REVIEW" | "SUBMITTED" | "APPLIED" | "FAILED" | "INTERVIEW" | "REJECTED" | "WITHDRAWN";
  channelState: string;
  draftSubject?: string;
  draftMessage?: string;
  whatsappHandoffUrl?: string;
  confirmationReference?: string;
  notes?: string;
  followUpAt?: string;
  appliedAt?: string;
  hasUnreadReply?: boolean;
  latestReplySummary?: string;
  lastReplyAt?: string;
  createdAt: string;
  updatedAt: string;
}

export interface ApplicationReplyRecord {
  id: string;
  applicationId: string;
  emailAccountId?: string;
  messageId: string;
  inReplyTo?: string;
  fromEmail: string;
  fromName?: string;
  subject?: string;
  bodySnippet?: string;
  fullBody?: string;
  classification: "INTERVIEW" | "INFO_REQUESTED" | "OFFER" | "REJECTED" | "ACKNOWLEDGED" | "OTHER" | string;
  aiSummary?: string;
  suggestedStatus?: string;
  actionItems?: string;
  receivedAt: string;
  read: boolean;
  createdAt: string;
}

export interface UserNotificationRecord {
  id: string;
  applicationId?: string;
  replyId?: string;
  notificationType: string;
  title: string;
  message: string;
  read: boolean;
  externalMessageId?: string;
  senderEmail?: string;
  companyName?: string;
  actionItems?: string;
  fullSnippet?: string;
  createdAt: string;
}

export interface AttachmentInfo {
  id: string;
  variantId?: string | null;
  filename: string;
  documentType: string;
  sizeBytes: number;
  primary: boolean;
  downloadPath: string;
}

export interface UserProjectRecord {
  id: string;
  title: string;
  role?: string;
  duration?: string;
  technologies?: string;
  githubUrl?: string;
  liveUrl?: string;
  detailedDescription?: string;
  highlights?: string;
  createdAt: string;
  updatedAt: string;
}
