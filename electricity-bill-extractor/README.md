# Greek Electricity Bill Extractor

A Java 17 / Spring Boot web application prototype. A user uploads a PDF, JPG, or PNG electricity bill; a vision-capable model proposes the account holder and supply-address fields; the user reviews and edits those suggestions; only the confirmed form fields are saved.

> **Prototype notice:** this is not yet a production contract platform. It has no login, tenant isolation, consent workflow, persistent production database, async job queue, or security review. Do not expose it publicly or upload real customer bills until those controls are implemented and reviewed.

## What is implemented

- Upload PDF, JPG/JPEG, and PNG files up to 20 MB.
- Validate file name extension and file signature before sending it to the model.
- Extract locally with Ollama and a vision model (default `gemma3:4b`), or optionally use the OpenAI Responses API. Ollama mode needs no API key and sends no bill data to a cloud AI provider.
- In local mode, render PDF pages to images on the computer before sending them to Ollama; support up to eight PDF pages per upload.
- Request strict JSON for `fullName`, `address`, `postalCode`, `cityArea`, and `supplyNumber`. Ask the model to return `null` rather than guess.
- Review/edit the fields and validate required fields and a five-digit Greek postal code before saving.
- Enter and save the fields manually without an AI service or API key.
- Show response duration, reported input/output tokens, estimated per-request cost, and model on the review page.
- Save only the reviewed fields and timestamp; do not persist the original bill.
- Default to in-memory H2 for local development. PostgreSQL can be selected with environment variables.

The OpenAI API key is never embedded in source or committed configuration. Local Ollama extraction and manual entry run without an API key. All AI suggestions must still be checked against the uploaded bill before saving.

## Run locally (Windows PowerShell)

Requirements: JDK 17 or newer and an internet connection to download Maven dependencies. The repository includes the Maven wrapper. For free local AI, install [Ollama for Windows](https://ollama.com/download) and download the default vision model once from PowerShell:

   ```powershell
   ollama pull gemma3:4b
   ```

   The model download is about 3.4 GB and needs enough memory to run. Ollama must be running locally (the Windows app normally starts it).

1. In PowerShell, from the repository root, start the secure local launcher:

   ```powershell
   .\run-local.ps1
   ```

   The launcher asks which mode to use and defaults to **Ollama (free/local)**. Choose OpenAI only if you have API billing/credits; choose Manual to skip AI. Ollama mode checks that its local server and model are available. The launcher automatically chooses an unused port from 8080 through 8090. The first run downloads dependencies and compiles the project.

2. Open the localhost URL printed by the launcher. In Ollama mode, upload a bill, wait for local extraction, verify every value against the source, then submit. In Manual mode, select **Enter the bill details manually instead**, fill the form, and submit. The health endpoint is `/api/health` on that same port.

3. Run automated tests with:

   ```powershell
   .\mvnw.cmd test
   ```

The local default is an in-memory database, so submissions disappear when the process exits. For PostgreSQL, supply `DATABASE_URL`, `DATABASE_USERNAME`, and `DATABASE_PASSWORD`; use a local/private database and keep credentials outside source control. Example URL shape: `jdbc:postgresql://localhost:5432/electricity_bills`.

### Provider configuration

| Environment variable | Default | Purpose |
|---|---|---|
| `AI_PROVIDER` | `ollama` | `ollama`, `openai`, or `manual`; the launcher also defaults to Ollama |
| `OLLAMA_BASE_URL` | `http://127.0.0.1:11434` | Local Ollama server address |
| `OLLAMA_MODEL` | `gemma3:4b` | Vision model to run locally; download it with `ollama pull gemma3:4b` |

Local Ollama usage has no API token charge. The computer uses electricity and needs sufficient memory; local extraction performance and accuracy depend on the machine and model. This application does not send local-mode bill images to OpenAI.

### Optional OpenAI configuration

| Environment variable | Default | Purpose |
|---|---|---|
| `OPENAI_API_KEY` | unset | Required secret for extraction |
| `OPENAI_MODEL` | `gpt-6-luna` | Model name; select a vision-capable model enabled for your API account |
| `OPENAI_BASE_URL` | `https://api.openai.com/v1` | API base URL |
| `OPENAI_INPUT_USD_PER_MILLION` | `0.10` | Standard input-token price used for the displayed estimate |
| `OPENAI_OUTPUT_USD_PER_MILLION` | `0.50` | Standard output-token price used for the displayed estimate |
| `OPENAI_USD_TO_EUR` | `0.92` | Illustrative exchange rate; update it for the reporting date |

The default rates/model are a dated example based on the public [OpenAI API pricing page](https://developers.openai.com/api/docs/pricing) consulted on 15 December 2026. Pricing, model availability, image-token accounting, and exchange rates change. Confirm before using this for invoices or reports. The estimate uses the API response's reported token counts:

$$\text{estimated EUR} = \left(\frac{\text{input tokens} \times \text{input USD/M tokens} + \text{output tokens} \times \text{output USD/M tokens}}{1{,}000{,}000}\right) \times \text{USD-to-EUR rate}$$

Image/PDF processing may consume different numbers of tokens depending on page count, resolution, and model processing. The app displays provider-reported usage, not a guessed fixed token count. The displayed value is an estimate, not the provider invoice; it excludes taxes and any provider-specific surcharges.

## How the code works (walk-through)

1. `index.html` presents a browser form with an explicit PDF/JPG/PNG allow-list.
2. `BillController` receives the multipart upload and invokes `BillExtractionService`.
3. `BillValidator` enforces non-empty input, a 20 MB maximum, the expected extension, and the matching file signature. This blocks common accidental mismatches; it is not malware scanning.
4. `OpenAIService` either sends the document to the configured OpenAI API or, in local mode, renders PDF pages and sends image data to Ollama. Both modes request structured JSON. The extraction prompt excludes confusing identifiers such as payment codes and tax IDs.
5. The structured response is mapped to the form. Unknown values remain blank for a person to enter. The model never gets to submit the contract.
6. `review.html` displays editable inputs and the call's usage/cost metadata. Bean Validation validates the edited fields again on the server.
7. `BillController` stores the accepted fields through `ElectricityBillRepository`. The original upload is not written to disk or database. Local H2 is volatile; PostgreSQL persistence is opt-in.

A successful extraction is not evidence that the values are correct. Supply numbers and identity/address values must always be checked by the reviewer.

## Architecture for a production service (1,000 bills/day)

The prototype is synchronous. For the expected scale, make ingestion asynchronous so a slow model does not hold a web request open. Below is a proposed Azure deployment, not resources already provisioned by this repository.

```mermaid
flowchart LR
    U[Customer browser] -->|HTTPS, OIDC login| FD[Azure Front Door + WAF]
    FD --> WEB[Azure Container Apps: Spring Boot web]
    WEB -->|create job + metadata| DB[(Azure Database for PostgreSQL Flexible Server)]
    WEB -->|temporary encrypted upload| BLOB[(Private Azure Blob Storage)]
    WEB -->|enqueue job ID| BUS[Azure Service Bus queue]
    BUS --> WORKER[Container Apps extraction worker]
    WORKER -->|read short-lived file| BLOB
    WORKER -->|managed secret retrieval| KV[Azure Key Vault]
    WORKER -->|HTTPS Responses API| AI[OpenAI vision-capable model]
    WORKER -->|fields, usage, status| DB
    WORKER -->|delete file after processing/TTL| BLOB
    WEB -->|poll job status| DB
    WEB -->|review and confirm fields| U
    WEB -->|audit events and metrics| MON[Application Insights + Log Analytics]
    WORKER -->|latency, tokens, failures, field corrections| MON
    DB -->|PITR backups| BACKUP[Encrypted backup retention]
```

### Components, storage, and retention

- **Front Door/WAF:** public HTTPS endpoint, TLS, managed WAF rules, rate limits, bot protection. Enforce authentication at the app/API as well; do not treat the edge as identity.
- **Web + worker:** separate Spring Boot web and worker roles in Azure Container Apps. Web validates/accepts and shows job status; a queue decouples model time from HTTP. Start with one worker replica and autoscale on queue depth; impose per-tenant concurrency and daily quotas.
- **Queue:** Azure Service Bus Standard; messages contain a random job ID only, never the bill contents or personal values. Retry transient failures with bounded exponential backoff; dead-letter after three attempts.
- **Uploads:** private Blob Storage, encryption at rest, short-lived scoped access, randomized object key. Set lifecycle deletion at 24 hours; delete immediately after successful extraction unless support/legal policy specifically requires short retention. Keep no public blob access.
- **Business data:** PostgreSQL stores the human-confirmed fields, status, timestamps, model/version, usage, and a random bill/job ID. Example initial retention: 90 days for submitted contract fields only if business/legal process allows it; then delete or move under the contract system's documented retention policy. These values are personal data; apply GDPR controls, access logs, encryption, subject-access/deletion handling, and a DPA with the model provider.
- **Secrets:** API key in Key Vault; Container Apps uses managed identity to retrieve it. Rotate it, scope it to the service, and never put it in job messages or logs.
- **Observability:** Application Insights/Log Analytics receives structured logs with correlation/job IDs, not names, addresses, supply numbers, file bytes, or API keys. Retain operational logs 30 days by default; configure longer only for a documented need.
- **Backups:** PostgreSQL point-in-time recovery for an initial 7-day window, encrypted; test restore monthly. Keep production and non-production subscriptions/resources separate.

### Slow, unavailable, or inaccurate AI

- Browser receives a job ID quickly and can poll; no long model call is tied to a browser connection.
- Worker has bounded timeouts, two retries for transient 429/5xx/network errors with jitter, and a dead-letter/manual-review state after three total attempts. Respect `Retry-After`, cap concurrency, and use a circuit breaker during a provider outage.
- Do not retry malformed/low-quality documents indefinitely. Let the reviewer manually enter the values or upload a clearer scan.
- Missing/ambiguous fields are returned as null, remain blank, and are explicitly marked for review. Require user confirmation for every value and add a stricter secondary check for supply number shape/check digit only after validating the actual Greek market formats with domain owners.
- Never create or activate a supply contract automatically from unreviewed model output. Keep a correction audit trail without copying the entire bill into logs.

### Monthly reliability checks

Track daily volume, successful-extraction rate, null rate by field, human correction rate by field/provider, field exact-match audit sample, p50/p95/p99 latency, timeout/429/5xx rates, queue age/depth, retry/dead-letter counts, spend per bill, and provider/model version. Alert on extraction failure >2% for 15 minutes, p95 >30 seconds, queue age >5 minutes, any unreviewed contract submission, or cost/bill >2x the trailing 7-day baseline. On day 30, compare these metrics to week one, sample at least 100 reviewed bills for field-level accuracy, check model drift and provider mix, reconcile token costs to invoices, test a database restore and a dead-letter replay, review security/audit events, and document incidents and corrective actions.

## Cost estimate (illustrative, not a cloud quote)

Assumptions: 30,000 bills/month (1,000 × 30), West Europe, 730 hours/month, one minimum 0.5-vCPU/1-GiB web replica for responsiveness, 1-vCPU burstable PostgreSQL allowance, 32 GiB database storage, 10 GiB temporary bill staging, 5 GB/month diagnostic-log ingestion, and 10 GB outbound transfer. Azure prices vary by region, agreement, free grants, backup use, and traffic; confirm each line in the [Azure Pricing Calculator](https://azure.microsoft.com/pricing/calculator/) before approval.

| Item | Estimate math | Monthly USD (approx.) |
|---|---:|---:|
| Container Apps web minimum | 0.5 vCPU × 730 × 3,600 × $0.000024 + 1 GiB × 730 × 3,600 × $0.000003; before any free grant | $39.42 |
| PostgreSQL compute | Planning allowance for 1-vCPU burstable instance × 730 h; confirm selected SKU/region in calculator | $20.00 |
| PostgreSQL storage | 32 GiB × assumed $0.115/GiB-month | $3.68 |
| PostgreSQL backup allowance | 7-day backup/PITR storage allowance | $4.00 |
| Temporary Blob + operations | 10 GiB short-lived storage plus requests | $1.00 |
| Key Vault | Secret operations allowance | $1.00 |
| Application Insights / Logs | 5 GB × assumed $2.76/GB ingestion | $13.80 |
| Front Door Standard/WAF allowance | Base/requests planning allowance; confirm SKU and WAF pricing | $35.00 |
| Network egress allowance | 10 GB outbound | $5.00 |
| **Cloud subtotal** | Sum of above | **$122.90** |

AI is separate from cloud infrastructure. For a planning example of **4,000 input tokens + 250 output tokens per bill**, and the configured standard prices of **$0.10/$0.50 per million tokens**:

$$\text{USD/bill} = (4{,}000 \times 0.10 + 250 \times 0.50) / 1{,}000{,}000 = \$0.000525$$

$$30{,}000 \times \$0.000525 = \$15.75/month; \quad \$15.75 \times 0.92 = €14.49/month$$

At the same assumed volume/usage, combined illustrative total is **$138.65 ≈ €127.56/month** at $1 = €0.92, before VAT. This token assumption is not measured; images and multi-page PDFs can raise input usage substantially. Model cost should be recalculated from actual API usage records. The above cloud estimate excludes staff, support, authentication/identity licensing, penetration testing, disaster-recovery region, higher availability, long-term archives, and larger-than-assumed traffic/log ingestion; production may cost more.

## Model choice and comparison plan

**Default prototype choice: `gpt-6-luna`** (configured through `OPENAI_MODEL`). The current public pricing page lists $0.10/1M input and $0.50/1M output tokens for this model. A low per-token price is useful at 30,000 bills/month, while a multimodal model can read the original scanned page without requiring selectable PDF text. Verify that this model remains available to your API account and supports the required image/PDF input before deployment.

Compare with **`gpt-6.1-terra`** as a higher-cost visual-reasoning alternative. The public pricing page lists $1/1M input and $5/1M output tokens. At the example 4,000/250 tokens, that is about **$0.00483 (€0.00444) per bill**, roughly 10× the default's token cost. Actual spend depends on image resolution/pages. Response-time and accuracy are not asserted here as measured results; benchmark both in the target region and API account.

Evaluation procedure:

1. Build a consented, de-identified benchmark of at least 300 bills spanning providers, one-/multi-page layouts, scans/photos, skew, glare, low resolution, Greek text, and different supply-number labels. Split by provider/layout (not random pages) into 60% development, 20% validation, 20% held-out test.
2. Create manually double-checked gold values. Normalize Unicode, whitespace, and postal-code formatting only; compare supply numbers exactly after documented spacing rules.
3. Run the same prompt and image inputs against each model. Measure field-level exact match, null/abstain rate, false confident reads, human correction rate, p50/p95 latency, provider errors, input/output tokens, and euros per successful reviewed bill. Report results with confidence intervals and by document-quality/provider slice.
4. Pilot candidate model on 5–10% of traffic behind feature flag, with human review unchanged. Roll back if exact-match or correction rates worsen.
5. Initial go/no-go targets (to agree with contract/compliance owners): at least 99.5% supply-number exact match, at least 98% exact match for each other required field, no critical false positive in the held-out sample, and p95 extraction under 20 seconds. Because 300 examples cannot statistically prove a 99.5% rare-error rate, continue monthly sampling and increase the test set before claiming that level.

Switch to the more capable model if the cheaper model misses the agreed field thresholds or causes greater total human-review cost; switch back if the stronger model's accuracy gain is immaterial and its incremental cost/latency is not justified. Re-run the benchmark on every model/prompt change.

## Commercial and operational readiness

Before charging for this workflow, establish whether model-provider processing, retention, region, and contract terms are acceptable for Greek customer personal data; complete a GDPR/legal review and DPIA as appropriate; define data controller/processor responsibilities; obtain user notice/consent; and make retention, deletion, and support procedures explicit. Confirm supplier-specific terminology with multiple Greek providers and the contract operations team.

Test at least these slices: every provider/layout, unreadable/rotated/blurred photos, multi-page PDF, Greek/Latin characters, missing fields, duplicate bills, wrong file extension/signature, >20 MB files, malicious/oversized payloads, network/API outages, 429/5xx responses, and concurrent uploads. Load-test 100 active users and a burst of 100 uploads/minute even if the daily average is lower. At 1,000/day, average arrival rate is only about 0.7/minute over 24 hours, but office-hour bursts and AI call duration determine queue/worker capacity. Use a staged rollout, kill switch, manual fallback, budget alert, and documented incident/rollback runbooks.

## First month taking over a live platform

| Week | Investigate and measure | Change | Deliberately leave unchanged |
|---|---|---|---|
| 1 — Learn and baseline | Read architecture, runbooks, contracts, incident history, privacy/security docs, deployment/release process; run the app in staging; map data flow and owners; baseline traffic, latency, failures, costs, and corrections. | Add only missing dashboards/alerts and access hygiene after review; record current behavior. | No model, prompt, schema, retention, or infrastructure migration before understanding business impact. |
| 2 — Verify | Sample reviewed bills; inspect field-level corrections by provider; review a11y, auth, logs for PII, secret rotation, backup/restore, dependency/CVE posture; replay representative failures in staging. | Add tests or low-risk operational fixes behind flags; quantify root causes and total cost per accepted bill. | No broad refactor or automatic submission of extracted data. |
| 3 — Improve cautiously | Load/soak test with realistic bursts; run the controlled model benchmark; review dead-letter, retry, queue, and fallback behavior; threat-model upload and data paths. | Pilot one bounded improvement with canary traffic, explicit success/error thresholds, and rollback plan. | Keep production model/prompt as rollback target; avoid changing multiple variables together. |
| 4 — Decide and document | Compare month-to-date SLOs, user corrections, spend, incidents, model drift, and restore exercise to baseline; interview operators and support. | Present prioritized roadmap with risk, impact, owner, estimate; promote only changes that meet guardrails; publish updated runbooks. | Leave stable components alone where evidence does not justify a change; do not treat three sample bills as proof of general accuracy. |

## Sample bill results: not generated yet

No sample bill files were present in the workspace when this README was written, and no `OPENAI_API_KEY` was available for real provider calls. I therefore cannot truthfully provide extracted values, per-file response times, or actual input/output token counts. Do not substitute invented sample data. After the three bills are provided and the key is configured, process each bill through the app and record the JSON, usage, timestamps, and pricing rate used. A blank reporting template is at [results/sample-results-template.json](results/sample-results-template.json).

The application itself is validated with local tests; those tests do not call the external AI API or claim bill-extraction accuracy. The servlet container may use temporary storage while handling a multipart request; the app has no durable path for uploaded files, and does not intentionally retain them after request processing.
