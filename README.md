# 응원 메시지 월 MVP

기존 IntelliJ 프로젝트에 적용하는 Java 17 / Spring Boot 3.5.16 / Gradle 8.x / MariaDB 소스입니다.
별도 프론트엔드 빌드 없이 Spring MVC + Thymeleaf + CSS + JS로 구현했습니다.
빠른 구현을 위해 JPA 대신 Spring JDBC(JdbcTemplate)와 SQL 스키마를 사용합니다.
이 ZIP은 기존 Gradle Wrapper를 재사용하는 소스 교체 패키지이며, 자체 Wrapper를 포함하지 않습니다.

## 1. 기존 프로젝트에 적용 (Windows / IntelliJ)
1. 기존 프로젝트를 백업합니다. MariaDB의 기존 데이터는 삭제하지 않습니다.
2. IntelliJ 서버를 종료합니다.
3. 기존 프로젝트의 `src`를 프로젝트 밖으로 이동한 후 ZIP의 `src`를 복사합니다.
4. `build.gradle`, `settings.gradle`을 교체합니다. 기존 `gradle/wrapper`, `gradlew`, `gradlew.bat`는 그대로 둡니다. Gradle 8.14.x를 권장합니다.
5. Gradle 동기화를 진행하고 JDK 17, IntelliJ IDEA 빌드/실행 설정을 유지합니다.
6. 새 프로젝트의 `application.properties`에는 DB 자동 설정 제외가 **없습니다**. 예전 application.yml을 병행 사용하지 마세요.
7. 아래 환경변수를 실행 구성에 설정하고 MessagewallApplication.main() 실행합니다.

## 2. DB
기존 messagewall 데이터베이스 및 messagewall_user 계정을 이미 만들었다면 다시 생성할 필요가 없습니다.
다만 같은 이름의 테이블이 이미 있다면 충돌이 발생할 수 있으므로, 운영 데이터가 없는 신규 DB에서 시작하는 것이 안전합니다.
기존 데이터는 자동 삭제하지 않습니다. schema.sql이 4개 테이블을 없을 때만 생성하며 구조 변경용 마이그레이션은 하지 않습니다.

DB가 없는 경우 MariaDB 관리자 계정으로 실행:
```sql
CREATE DATABASE IF NOT EXISTS messagewall CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'messagewall_user'@'localhost' IDENTIFIED BY '실제_강력한_DB_비밀번호';
GRANT ALL PRIVILEGES ON messagewall.* TO 'messagewall_user'@'localhost';
```
이미 사용자 계정이 있으면 CREATE USER를 실행하지 마세요.

실행 → 실행 구성 편집 → 환경 변수:
- DB_URL=jdbc:mariadb://localhost:3306/messagewall (기본값)
- DB_USER=messagewall_user (기본값)
- DB_PASSWORD=실제DB비밀번호 (필수)
- ADMIN_PASSWORD=별도의 강력하고 고유한 관리자 비밀번호 (12자 이상, UTF-8 72바이트 이하, 필수)

PowerShell에서 실행할 경우 예시(비밀번호는 직접 입력; 세션 기록/파일에 남기지 않도록 주의):
```powershell
$env:DB_PASSWORD = Read-Host "DB password"
$env:ADMIN_PASSWORD = Read-Host "Admin password"
.\gradlew.bat bootRun
```
관리자 아이디: admin / 위 ADMIN_PASSWORD 값.

## 3. URL
| URL | 화면 |
| --- | --- |
| http://localhost:8080/write | 응답 작성 |
| http://localhost:8080/admin | 실제 입금 등록 및 응답 검수(로그인 필수) |
| http://localhost:8080/wall | 공개 메시지 월 |
| http://localhost:8080/edit | 응답 조회 및 수정 |

## 4. 기능 및 운영 규칙
- 응답: 입금자명 + 입금액 + 닉네임 + 텍스트 및/또는 이미지 + 수정 비밀번호. 후원 금액은 입금액과 동일한 값으로 처리하고, 별도 공개 메시지의 amount 컬럼에 저장합니다. 성공 팝업은 "확인되었습니다. 관리자 검토 후 등록됩니다."입니다.
- 이미지: JPG/PNG 3MB까지 업로드, 형식과 해상도 확인, 최대 1600px로 리사이즈 후 PNG로 재인코딩하여 MariaDB에 저장합니다. 파일명, EXIF 및 원본 파일은 저장하지 않습니다. DB 저장으로 단일 서버 호스팅 시 별도 파일 볼륨이 필요 없습니다. 사진이 많은 서비스에는 오브젝트 스토리지로 전환을 권장합니다.
- 관리자는 실제 계좌에서 확인한 입금을 건별로 중복 없이 등록해야 합니다. 응답의 입금자명·금액이 일치하는 입금만 선택하여 승인 가능. 한 입금 건은 한 메시지에만 연결됩니다. 동일 금액 여러 건이면 관리자가 실제 입금 건을 구분하여 선택합니다. 이미 연결된 입금은 반려 후 다시 연결할 수 있습니다.
- 집계는 승인 메시지가 아니라 관리자가 등록한 실제 입금 원장을 기준으로 합니다. 동일 입금자명은 한 사람으로 계산하므로 동명이인/다른 계좌명 사용 등은 정확히 구분할 수 없습니다. 필요하다면 고유 후원자 관리 기능을 추후 추가하세요.
- 공개 메시지 월에는 닉네임/이미지/텍스트만 노출합니다. 2열 카드 CSS이며 애니메이션, 자동 갱신은 제외했습니다. 행사에서는 브라우저 새로고침으로 최신 메시지를 확인합니다. 전체 화면 버튼 제공.
- 응답 조회는 입금자명+입금액+닉네임+수정 비밀번호를 요구합니다. 동일 비밀번호를 설정한 여러 응답을 모두 표시하고, 다른 비밀번호를 설정한 응답은 해당 비밀번호로 별도 조회합니다. 조회 권한은 10분간 유효합니다. 닉네임·텍스트·이미지만 수정할 수 있으며 입금 정보는 관리자가 다시 확인해야 하므로 수정 대상에서 제외했습니다. 수정하면 승인 메시지도 대기 상태로 돌아가고 재승인해야 다시 공개됩니다. 새 이미지와 삭제를 동시에 선택하면 새 이미지가 우선합니다.
- 행사 종료 버튼: 승인된 메시지와 최종 합계만 남기고 미승인 응답과 입금 원장, 확인 정보/수정 비밀번호 해시를 삭제합니다. 이후 등록·수정·승인은 차단됩니다. 공개 메시지에 동의한 닉네임·금액·텍스트·이미지는 보존합니다. 이 버튼은 운영 DB의 논리 삭제만 수행합니다. 백업, 로그, 임시파일, 별도 원장 등은 운영자가 보존 정책에 따라 파기해야 합니다. 행사 데이터는 새 DB에서 운영하세요. 공개 메시지 자체의 보관 기간/관리자 연락처는 실제 이벤트 안내에 맞추어 공개 전 수정하세요.

## 5. 네 가지 흐름 검증
1. /write에서 가상 입금자 A, 10000원, 닉네임 Test, 응원 문장, 수정 비밀번호를 입력하고 제출. 팝업 확인.
2. /wall에는 아직 메시지가 없어야 함.
3. /admin 로그인. 실제 입금 A, 10000원 등록 → 응답에 일치 입금 선택 → 승인.
4. /wall에 카드 표시. 집계 1명/10000원.
5. 동일 조건 다른 메시지 등록 후 같은 입금 재사용으로 승인할 수 없는지 확인.
6. /edit에서 세 정보와 수정 비밀번호 조회. 같은 비밀번호 응답 모두 표시. 다른 비밀번호로 조회 실패 확인.
7. 텍스트 또는 이미지 수정 후 /wall에서 사라지는지 확인. 관리자 재승인 후 복귀.
8. 텍스트만, 이미지만, 둘 다 등록 각각 확인. 잘못된 파일/둘 다 빈 값/금액 오류 확인.
9. 로그인 없이 /admin 접근 실패, 조회 없이 /edit/{id} POST 실패, 미승인 이미지 직접 URL 조회 실패 확인.
10. 테스트 DB에서만 종료 및 파기 확인. 운영 이벤트에서는 실제 종료 시점까지 실행 금지.

통합 테스트: `.\gradlew.bat test` (H2의 MariaDB 호환 모드 사용). 이 패키지 제작 환경에서는 Maven Central 연결 제약으로 실제 의존성 컴파일 및 통합 테스트 실행을 완료하지 못했습니다. 실제 MariaDB 및 Windows에 대한 검증도 필요합니다.

## 6. 호스팅 준비
Dockerfile을 포함합니다. 아직 실제 호스팅하거나 Docker 이미지를 테스트한 상태는 아닙니다.
- 서버 1대(Spring Boot) + MariaDB 1개. DB는 외부 공개 포트를 열지 않습니다.
- 서버에 DB_URL, DB_USER, DB_PASSWORD, ADMIN_PASSWORD, SERVER_ADDRESS=0.0.0.0, COOKIE_SECURE=true 환경변수 설정.
- HTTPS 리버스 프록시/호스팅 서비스 TLS 설정 필수. 비밀번호를 Git, Dockerfile, 공개 화면에 기록하지 마세요.
- 외부 공개 전에 로그인, /edit/search, /write에 서버/프록시 수준 요청 횟수 제한과 최대 본문 크기(4MB)를 추가하세요. 앱에는 로그인/CSRF 보호, 이미지 제한, 수정 비밀번호 해시, 세션별 조회 간격 제한이 포함되어 있으나 분산 공격 방어는 별도입니다.
- DB 백업과 이벤트 종료 후 보관/파기 정책을 마련합니다. 비밀 없는 테스트 데이터로 사전 리허설.
- 실행 환경을 인터넷에 노출할 때에는 Spring Boot 지원 상태와 모든 라이브러리의 보안 패치를 확인하세요.
- 디자인 수정은 src/main/resources/templates 및 static/css/style.css만 변경하면 됩니다.
