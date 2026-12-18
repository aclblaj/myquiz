# MyQuiz — ghid pentru dezvoltatori și operatori

Acest document ajută la configurarea, compilarea, instalarea și operarea serviciilor MyQuiz. Nu este ghid pentru profesori sau studenți.

## Prezentare

MyQuiz gestionează cursuri, autori și bănci de întrebări. Include import Excel și arhive ZIP, căutare și filtrare, detectarea duplicatelor, urmărirea erorilor, export Moodle, interfață web Thymeleaf și autentificare JWT.

### Module și servicii

| Modul/serviciu | Rol | Port uzual |
|---|---|---:|
| `myquiz-app` | API REST business stateless; nu servește UI | 8082 |
| `myquiz-thymeleaf` | Interfață web care consumă API-urile | 8080 |
| `myquiz-auth` | Login, înregistrare și emitere JWT | 8090 |
| `myquiz-iam` | Utilizatori, roluri și permisiuni; intern în Compose | 8888 |
| PostgreSQL | Date business și IAM | 5432 host / 5433 Compose |
| `myquiz-api` | Contract HTTP business comun; nu este serviciu | — |
| `myquiz-error-contract` | Contract de erori comun; nu este serviciu | — |

## Cerințe

- JDK 25 LTS
- Maven 3.9.11 sau o versiune 3.9 compatibilă
- PostgreSQL 18.4 pentru pornire directă; folosește clientul `psql` 18 pentru provisioning-ul curat
- Docker Engine/Desktop și Docker Compose v2 pentru containere
- PowerShell pentru comenzile de mai jos

Spring Boot este fixat la 4.0.3. Maven compilează cu `maven.compiler.release=25`.

## Secrete și configurare

1. Creează `.env` pornind de la `.env.example`; păstrează `.env` local și nu îl comite.
2. Completează `POSTGRES_PASSWORD`, `BUSINESS_DB_PASSWORD`, `IAM_DB_PASSWORD`, `JWT_SECRET` și `IAM_INTERNAL_SERVICE_KEY`. Cheile JWT și de serviciu trebuie să fie aleatorii, puternice și diferite; folosește cel puțin 32 de octeți pentru fiecare.
3. La instalarea curată cu profilul local Docker, administratorul inițial este `admin/admin`. Schimbă parola după primul login și înainte ca instanța să fie accesibilă din afara mediului local. Poți seta `IAM_BOOTSTRAP_ADMIN_PASSWORD` în `.env` ca să înlocuiești parola inițială. În afara profilului Docker, IAM cere o parolă de bootstrap de cel puțin 12 caractere.
4. PostgreSQL folosește două baze (`BUSINESS_DB`, `IAM_DB`) și conturi runtime independente. App folosește `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` și `SPRING_DATASOURCE_PASSWORD`; IAM folosește `IAM_DATASOURCE_URL`, `IAM_DATASOURCE_USERNAME` și `IAM_DATASOURCE_PASSWORD`. În Compose, conturile provin din `BUSINESS_DB_USER/PASSWORD` și `IAM_DB_USER/PASSWORD`.
5. Configurează URL-urile și secretele echivalente în mediul proceselor la pornirea directă.

Datele IAM și business se păstrează în baze separate pe aceeași instanță PostgreSQL. Fiecare serviciu primește numai contul bazei de care are nevoie. Nu conecta o instalare existentă la noile scripturi de bootstrap și nu muta datele până când procedura de transfer și rollback nu este aprobată și verificată.

Instalarea inițială pornește cu o configurație IAM nouă și contul local `admin/admin`; nu este necesar transferul utilizatorilor/rolurilor dintr-o instalare anterioară. Checklist-ul [transfer IAM](data/transfer-existing-iam.md) rămâne opțional doar dacă există date vechi care trebuie păstrate.

## Instalare curată — profil Docker curent

Acești pași sunt pentru un mediu nou, fără date ce trebuie păstrate. La prima inițializare a volumului, Compose creează separat bazele și rolurile IAM/business și aplică `data/init-iam-database.sql` plus `data/init-business-database.sql`.

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
# Editează .env și completează valorile secrete obligatorii.
docker compose --env-file .env -f infrastructure/docker/docker-compose.yml --profile dev config --quiet
docker compose --env-file .env -f infrastructure/docker/docker-compose.yml --profile dev up -d --build
```

Deschide interfața la `http://localhost:8080`, API-ul la `http://localhost:8082/api` și Swagger UI la `http://localhost:8082/swagger-ui/index.html`. PostgreSQL este expus hostului pe portul `5433`; IAM rămâne intern rețelei Compose. Schimbă `BUSINESS_DB`, `IAM_DB` sau URL-urile datasource independent când bazele folosesc alte nume/adrese.

Scripturile PostgreSQL rulează numai pentru un volum nou. Pentru volume deja inițializate ele nu mută și nu repară datele. Nu folosi `down -v` pe un mediu cu date de păstrat.

Pentru o bază business existentă, aplică patch-urile SQL versionate explicit înainte de a porni o versiune care adaugă tabele sau coloane noi. Joburile persistente pentru ștergerea duplicatelor cer `data/add-duplicate-deletion-jobs.sql`, iar statusul legăturilor duplicate cere `data/add-question-duplicate-status.sql`; rulează-le cu `psql` pe baza business înainte de deployment. Patch-ul statusului setează legăturile vechi la `OPEN` și acceptă doar `OPEN`/`RESOLVED`. Scripturile pot fi reluate; nu există migrare automată Flyway/Liquibase, iar `ddl-auto=validate` nu modifică schema. Inspectează scripturile și fă backup înainte de aplicare.

### Joburi asincrone și operații destructive

`POST /api/courses/{id}/delete-duplicate-questions` răspunde `202` cu `jobId`; răspunsul poate conține deja o stare terminală dacă jobul a fost respins din cauza cozii pline. Interoghează `GET /api/courses/delete-duplicate-questions/jobs/{jobId}`. Joburile terminale și legătura lor cu istoricul se păstrează fără ștergere automată. `DELETE /api/data/deleteall` șterge și istoricul joburilor împreună cu datele business, păstrând utilizatorii, rolurile și permisiunile.

La repornire, joburile `QUEUED` și `RUNNING` sunt marcate `INTERRUPTED`; aplicația nu reia automat o ștergere care poate să fi avut efect parțial. Ștergerea întrebărilor și salvarea istoricului sunt tranzacții separate: dacă istoricul nu se salvează după ștergere, jobul poate fi `FAILED` chiar dacă datele au fost șterse. Verifică întrebările rămase și starea istoricului înainte să trimiți manual un job nou; joburile terminale nu se reiau automat. Pentru o bază business este suportată o singură instanță `myquiz-app`, deoarece recuperarea la pornire și executorul sunt locali procesului; nu scala serviciul până la introducerea coordonării persistente a workerelor.

`DELETE /api/data/deleteall` este ireversibil și cere permisiunea `CLEAN_DATABASE`; dacă există joburi de ștergere în `QUEUED` sau `RUNNING`, răspunde cu `409 CONFLICT`. Exportă și verifică backupul înainte de a-l folosi. Limitele multipart sau ZIP depășite răspund cu `413 Payload Too Large` și codul Problem Details `PAYLOAD_TOO_LARGE`. Încărcările de folder raportează erorile fiecărui ZIP în rezultatul per fișier.

## Pornire directă pe mașină

Creează o instanță PostgreSQL goală și provision-ează bazele/rolurile IAM și business. Scriptul cere parolele conturilor runtime fără a le scrie în SQL:

```powershell
psql -h localhost -p 5432 -U postgres -d postgres -f data/provision-clean-databases.sql
```

Setează variabilele necesare în PowerShell înainte de a porni serviciile. Pentru un mediu local de încercare poți folosi variabile temporare în fiecare terminal:

```powershell
$env:SPRING_DATASOURCE_URL = "jdbc:postgresql://localhost:5432/myquiz_business"
$env:SPRING_DATASOURCE_USERNAME = "myquiz_business_app"
$env:SPRING_DATASOURCE_PASSWORD = "<parola business cerută la provisionare>"
$env:IAM_DATASOURCE_URL = "jdbc:postgresql://localhost:5432/myquiz_iam"
$env:IAM_DATASOURCE_USERNAME = "myquiz_iam_app"
$env:IAM_DATASOURCE_PASSWORD = "<parola IAM cerută la provisionare>"
$env:FRONTEND_URL = "http://localhost:8080"
$env:MYQUIZ_IAM_URL = "http://localhost:8888/api"
$env:MYQUIZ_API_BASE_URL = "http://localhost:8082/api"
$env:AUTH_API_URL = "http://localhost:8090/api/auth"
$env:JWT_SECRET = "<secret aleatoriu>"
$env:IAM_INTERNAL_SERVICE_KEY = "<cheie aleatorie distinctă>"
$env:IAM_BOOTSTRAP_ADMIN_PASSWORD = "<parola inițială, dacă este necesară>"
```

Construiește reactorul. Apoi, într-un terminal separat pentru fiecare serviciu, rulează din rădăcina repository-ului:

```powershell
mvn clean install
mvn -pl myquiz-iam spring-boot:run
mvn -pl myquiz-auth spring-boot:run
mvn -pl myquiz-app spring-boot:run
mvn -pl myquiz-thymeleaf spring-boot:run
```

Ordinea recomandată este IAM, auth, API, apoi interfață. Setează separat datasource-ul IAM și `IAM_PORT=8888` în terminalul IAM; în terminalele auth, API și Thymeleaf setează `SERVER_PORT` la `8090`, `8082`, respectiv `8080`. Variabilele de URL din exemplu permit serviciilor să comunice prin loopback. Verificarea pornirii directe a folosit `FRONTEND_URL`, conexiuni PostgreSQL separate și aceleași servicii/API ca profilul Compose.

## Build și teste

Din rădăcina repository-ului:

```powershell
mvn clean install
mvn -q test
mvn -q -pl myquiz-app -am -Ppostgres-it verify
```

- `mvn test` este suita rapidă; testele app folosesc H2 și nu folosesc PostgreSQL-ul dezvoltatorului.
- Profilul `postgres-it` pornește PostgreSQL temporar prin Testcontainers și necesită Docker.
- Ultima verificare completă (2026-10-22): suita rapidă a reactorului are 360 teste, 0 eșecuri/erori și 2 omise; integrarea PostgreSQL are 9 teste trecute. Omisiunile rapide sunt documentate în [`prompt/test-sd.md`](prompt/test-sd.md).
- Strategia și gruparea testelor sunt în [`prompt/test-sd.md`](prompt/test-sd.md).

## Funcționalități și format Excel

Importul acceptă `.xlsx` și `.xls`. Prima foaie conține întrebări cu alegere multiplă și antetele cerute de interfața de import; a doua foaie poate conține întrebări adevărat/fals. Limitele implicite sunt 150 MB/fișier și request, 500 intrări ZIP, 50 MiB/intrare, 500 MiB expandat și raport de compresie 100:1; toate se configurează prin variabilele din `.env.example`. Fluxurile și limitele sunt descrise în [`prompt/upload-sd.md`](prompt/upload-sd.md).

Pentru funcționarea Ollama, pornește separat serviciul Ollama și configurează `OLLAMA_API_URL`; funcționalitatea AI este opțională.

Interfața Thymeleaf folosește componente comune pentru filtre, paginare și confirmări. Editorul MC păstrează patru răspunsuri fixe, iar TF două rânduri True/False cu ponderile independente. Fluxurile de editare și salvare funcționează fără JavaScript; încărcarea automată a opțiunilor și exemplele sunt îmbunătățiri opționale. Tool-urile AI/PDF necesită JavaScript. [Inventarul UI](prompt/util/ui-inventory.md) și [raportul de verificare](prompt/util/ui-verification.md) descriu migrarea și limitele verificate.

## Oprire și troubleshooting

```powershell
docker compose --env-file .env -f infrastructure/docker/docker-compose.yml --profile dev down
```

Această comandă păstrează volumele. Eliminarea lor șterge datele PostgreSQL și fișierele persistente; verifică volumul și backup-ul înainte de orice ștergere.

Pentru probleme verifică mai întâi `docker compose ... ps`, health check-urile, variabilele obligatorii și porturile ocupate. Nu copia valori secrete în loguri, issue-uri sau comenzi afișate în terminalul partajat.

## Documentație

- [`guidelines.md`](guidelines.md) — reguli concise de dezvoltare și arhitectură.
- [`prompt/test-sd.md`](prompt/test-sd.md) — niveluri, grupare și date de test.
- [`prompt/*-sd.md`](prompt/) — proiectarea funcționalităților și serviciilor.
- [`prompt/util/plan.md`](prompt/util/plan.md) — planul activ, starea și lucrările rămase.
