# Electronics Service CMS

Spring Boot and MySQL customer management system for electronics service, warranty, maintenance, technician assignment, ticket tracking, follow-up logs, OTP-based closure, reports, and admin-controlled menu access.

## Main Features

- Role-based login for admin, employee, and technician users
- Admin user creation, user modification, inactive-user control, role master, and technician master
- Customer profile search by name or mobile number
- Customer product mapping and product/serial-number based ticket duplicate control
- Raise ticket flow with auto-generated financial-year service numbers
- Service category update from reports/action popup
- Ticket status/action update with remarks and view-log history
- OTP-based resolved flow and admin close-with-remarks flow
- Reports with pagination, category filtering, date filtering, edit history, and close/action controls
- Email, WhatsApp, and SMS configuration through environment variables
- Security hardening for headers, login messages, session cookies, backend menu checks, and secret-free config

## Local Run

1. Install Java 17, Maven, and MySQL.
2. Create or allow the app to create this database:

```sql
CREATE DATABASE electronics_service_mw;
```

3. Set the database password before running:

```powershell
$env:SPRING_DATASOURCE_PASSWORD="your-mysql-password"
mvn spring-boot:run
```

4. Open:

```text
http://localhost:8888/login
```

## Live Production Run

For a live HTTPS server, use the production profile so cookies are secure and Hibernate does not automatically change tables:

```powershell
$env:SPRING_PROFILES_ACTIVE="prod"
$env:SPRING_DATASOURCE_URL="jdbc:mysql://localhost:3306/electronics_service_mw?useSSL=false&serverTimezone=Asia/Kolkata"
$env:SPRING_DATASOURCE_USERNAME="cms_user"
$env:SPRING_DATASOURCE_PASSWORD="your-strong-live-db-password"
java -jar target/hrm-0.0.1-SNAPSHOT.jar
```

Before live schema changes, take a MySQL backup and apply reviewed migration SQL.

## Sample Data

Sample users are disabled by default for security. For a local training/demo database only, enable them with explicit passwords:

```powershell
$env:APP_SAMPLE_DATA_ENABLED="true"
$env:APP_SAMPLE_ADMIN_PASSWORD="Use-A-Strong-Password"
$env:APP_SAMPLE_EMPLOYEE_PASSWORD="Use-A-Strong-Password"
$env:APP_SAMPLE_TECHNICIAN_PASSWORD="Use-A-Strong-Password"
```

For production/live use, keep `APP_SAMPLE_DATA_ENABLED=false` and create users from the admin screen.

## Integration Settings

Configure integrations only with environment variables. Do not hardcode real keys or passwords inside source files.

```powershell
$env:APP_MAIL_ENABLED="true"
$env:SPRING_MAIL_USERNAME="your-mail-user"
$env:SPRING_MAIL_PASSWORD="your-mail-app-password"
$env:APP_WHATSAPP_ACCESS_TOKEN="your-whatsapp-token"
$env:APP_SMS_API_KEY="your-sms-api-key"
```

## Security Notes

- Database and mail passwords are read from environment variables.
- Login errors use a generic message to avoid username discovery.
- Session cookies are HTTP-only and SameSite Lax.
- Security headers and same-origin checks are applied to API requests.
- Important backend APIs validate both role and menu access.
