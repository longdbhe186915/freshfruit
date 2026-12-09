# ADR-001: Stack và cấu trúc thư mục

Status: Accepted | Ngày: 2026-12-09

## Quyết định

1. Java 25 LTS, Spring Boot 4.2.0, Thymeleaf theo Spring Boot, HTML/CSS/JS thuần, MySQL 9.7, Maven.
2. Một project duy nhất, không tách thư mục frontend/backend. Thymeleaf render trang ở server nên template phải nằm trong `src/main/resources`. Tách ra sẽ phải viết REST cho mọi trang, làm lại đăng nhập, CORS, chạy 2 server.
3. Code theo layout Maven, chia package theo feature (thay cho `src/domain`, `src/usecase` của template SDD-ADD), để mỗi thành viên làm trong package của mình.
4. `AGENTS.md`, `CLAUDE.md` đặt ở gốc repo, không dùng symlink từ `.agents/` (Git trên Windows hay hỏng symlink).
5. Tài liệu API viết Markdown trong `docs/api/` thay cho `openapi.yaml`.
6. ponytail cài dạng plugin, khai báo trong `.claude/settings.json`.
