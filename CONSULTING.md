# Consulting — Digital Banking Platform

## AS-IS (hiện trạng)
Xử lý chuyển khoản nội bộ đơn giản, chưa có sổ cái gấp đôi (double-entry ledger), chưa có khóa đồng thời khi nhiều giao động cùng tài khoản, chưa có idempotency key (dễ trừ tiền hai lần khi retry), chưa có audit trail chi tiết, xác thực chưa rõ ranh giới (customerId từ body dễ bị giả mạo).

## TO-BE (mục tiêu)
Hệ thống chuyển khoản doanh nghiệp: ACID trong một giao dịch, sổ cái gấp đôi (hai bản ghi SD/DK cân bằng), idempotency key ngăn trừ lặp, xác thực OIDC/JWT lấy quyền từ `sub` (không tin tưởng body customerId), transactional outbox cho sự kiện, reconciliation kiểm tra not đầu số, audit trail tất cả hành động kinh doanh. Cloud/DevOps: AKS + Helm + kind, OTel/Prometheus/Grafana, health check/rollback, IAM/Secrets, FinOps.

## Gap analysis
| Khoảng cách | AS-IS | TO-BE |
|---|---|---|
| Chuyển khoản | Chưa ACID | Một giao dịch PG: tiền + sổ cái + audit + outbox |
| Sổ cái | Chưa có | Double-entry ledger, reconciliation |
| Idempotency | Chưa có | Khóa PG advisory, từ chối payload không khớp |
| Xác thực | customerId từ body | JWT sub, OIDC iss/aud, RBAC CUSTOMER/ADMIN |
| Triển khai | Docker Compose | AKS + Helm + kind, OTel/Prometheus/Grafana |

## Risk assessment
- Rủi ro trừ tiền hai lần (idempotency): giảm bằng khóa advisory + từ chối payload sai (đã kiểm thử concurrent retry).
- Rủi ro vượt số dư (overdraw): giảm bằng khóa tài khoản theo thứ tự ID cố định, refresh sau khi khóa.
- Rủi ro rò rỉ thông tin tài chính: cache `no-store`, không lưu token, edge no-cache ruleset.

## ADR
Xem `ADR.md` (Azure + Cloudflare target; AKS lab; Cloudflare Zero Trust Access; Event Hubs opt-in; Key Vault qua Workload Identity).

## TCO (tham khảo)
Xem `COST_ANALYSIS.md`. LAB gần chi phí 0 (Docker Compose + LocalStack). AKS lab 1 node Free tier; production reference 3 node Standard.
