# Student Web — backend contract gaps

The frontend was mapped against the actual controllers and DTOs in the supplied source archive. The following items are intentionally not faked as working backend features.

| Requested capability | Existing backend evidence | Current web behavior | Backend work needed for full support |
|---|---|---|---|
| Email verification | `AuthDtos.RegisterResponse`; `StudentProfileDtos.SecurityInfo.emailVerified`; no student verify/resend controller mapping | Shows verified/unverified status | Add verification request/resend/confirm endpoints and email token lifecycle |
| Web device registration/revocation | `DeviceService.registerForLogin` validates `platform=ANDROID`; `AuthService.issueSession` does not associate WEB refresh token with a device; sign-out-others requires an already registered device key | Lists registered Android devices; current browser logout is supported | Add WEB platform registration, associate refresh token with device, and revoke-device endpoint |
| Support ticket | No student support controller/endpoint in supplied mappings | Configurable `mailto:` support form and FAQ | Add authenticated ticket create/list/reply endpoints and admin queue |
| Global chapter/subject text search | `SearchService` / `QuestionSearchRepository` searches question external ID, content-item number label and question stem; subject/paper/chapter are filters, not searchable result types. | Subject names/codes are matched locally from the subject catalogue; question search includes chapter/subject metadata and can be filtered by subject/paper/chapter. | Add a unified search endpoint for subject, paper, chapter and question result types. |
| Board/year search filters | `SearchController` supports `q`, subject, paper, chapter, language, type and difficulty only | Shows filters supported by API; source board/year is displayed in reader where available | Add boardCode/year params to controller, repository query and result DTO |
| Synced continue-reading | No student reading-progress endpoint found | Stores last question in this browser's localStorage only | Add progress endpoint with user, chapter/question and updated timestamp |
| Localized backend validation/error messages | Spring validation and exception responses currently expose server-authored message text without a language field/code. | Network and generic HTTP fallback errors are bilingual; specific backend messages are displayed verbatim so the original meaning is not lost. | Add stable error codes and localized message catalogs or return both `messageBn` and `messageEn`. |
| Localized plan description | `CommerceDtos.PlanResponse` has one `name` and one `description` | Renders configured backend text exactly | Add `nameBn/nameEn` and `descriptionBn/descriptionEn` or localized plan resource |
| Edition-specific chapter mapping | Public catalogue exposes book editions and paper chapters separately; chapter list is paper-scoped | Displays edition metadata and the paper's chapter list | Add an edition-to-chapter relation/endpoint if edition changes chapter availability |

No new backend endpoints were invented in this web patch.
