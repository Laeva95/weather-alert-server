# 서버 배포 가이드 (Oracle Cloud Always Free + Docker Compose)

구성: Oracle 무료 VM 한 대에 **MySQL + 앱 + Caddy**를 Docker Compose로 띄운다.
Caddy가 Let's Encrypt 인증서를 자동으로 받아 HTTPS를 제공한다. (안드로이드 앱은 기본적으로 http 통신을 막으므로 HTTPS가 필요)

```
인터넷 ──443/80──▶ Caddy ──▶ app:8080 (prod) ──▶ mysql:3306
```

> 무료 조건(사양, 회수 정책)은 바뀔 수 있으니 가입 전에 Oracle의 Always Free 안내 페이지를 확인한다.

---

## 0. 미리 확인 (내 PC)

1. Docker Desktop으로 prod 설정이 내 PC에서 뜨는지 먼저 확인한다 (README "prod 설정을 내 PC에서 확인").
   - `docker compose up -d --build` 후 http://localhost:8081 에서 회원가입·구독 등록이 되면 OK
2. 테스트 통과: `.\gradlew.bat test`
3. 서버에서 `git clone` 할 수 있도록 커밋을 GitHub에 push

## 1. Oracle Cloud 가입과 VM 만들기

1. Oracle Cloud Free Tier 가입 (카드 등록 필요. 본인 확인용 소액 승인 후 취소됨)
   - **홈 리전**은 나중에 바꿀 수 없고, 무료 자원은 홈 리전에서만 만들 수 있다. 서울이 목록에 없으면 `Japan East (Tokyo)` (기상청 API가 호출되는 것을 확인함).
     `South Korea North (Chuncheon)`은 무료 Arm 서버를 만들 수 없는 것으로 안내되어 있어 피한다
2. Compute → Instances → Create instance
   - Image: **Ubuntu 24.04**
   - Shape: **VM.Standard.A1.Flex (Arm)**, **1 OCPU / 6GB 메모리** (무료 한도는 합계 2 OCPU / 12GB)
     - "Out of capacity"가 나오면 시간을 두고 다시 시도하거나, `VM.Standard.E2.1.Micro`(1GB, AMD)로 만든다.
       1GB면 아래 "메모리가 작은 서버" 항목의 스왑을 꼭 설정한다.
   - Networking: public subnet, **Automatically assign public IPv4 address 켜기**.
     다시 시도할 때는 기존 VCN을 고른다 (매번 새로 만들면 VCN이 쌓인다)
   - SSH 키: "Generate a key pair" → **개인 키 파일을 다운로드해서 보관** (다시 받을 수 없음)
3. 만들어지면 **Public IP** 를 적어 둔다.

## 2. 방화벽 열기 (두 군데 모두)

**(1) Oracle 보안 목록**: Instance → Subnet → Security List → Add Ingress Rules

| Source CIDR | 프로토콜 | 포트 |
|---|---|---|
| 0.0.0.0/0 | TCP | 80 |
| 0.0.0.0/0 | TCP | 443 |

**(2) 서버 안의 iptables**: Oracle의 Ubuntu 이미지는 기본으로 22번 외에는 막혀 있다. SSH 접속 후:

```bash
sudo iptables -L INPUT -n --line-numbers   # REJECT 줄의 번호 확인 (보통 5)
sudo iptables -I INPUT 5 -m state --state NEW -p tcp --dport 80 -j ACCEPT    # 5 = REJECT의 번호
sudo iptables -I INPUT 5 -m state --state NEW -p tcp --dport 443 -j ACCEPT
sudo iptables -L INPUT -n --line-numbers   # 80, 443이 REJECT보다 위에 있는지 확인
sudo netfilter-persistent save
```

규칙은 위에서부터 적용되므로 REJECT 아래에 넣으면 효과가 없다.

> 둘 중 하나라도 빠지면 HTTPS 인증서 발급이 실패한다 (Caddy 로그에 timeout).

## 3. SSH 접속

```powershell
ssh -i C:\경로\ssh-key.key ubuntu@<공인IP>
```

(Windows에서 "permissions are too open" 오류가 나면 키 파일 속성 → 보안에서 본인 계정만 남긴다)

## 4. 도메인 (무료: DuckDNS)

1. https://www.duckdns.org 에 로그인 → 원하는 이름으로 subdomain 추가 (예: `myweather` → `myweather.duckdns.org`)
2. current ip 칸에 VM의 **공인 IP** 를 넣고 update
3. 확인 (내 PC): `nslookup myweather.duckdns.org` → 공인 IP가 나오면 OK

## 5. Docker 설치 (서버)

Docker 공식 문서(Install Docker Engine on Ubuntu)의 apt 저장소 방식대로 설치한다. 공식 설치 스크립트를 써도 된다:

```bash
curl -fsSL https://get.docker.com | sudo sh
sudo usermod -aG docker ubuntu   # sudo 없이 docker 명령 사용
exit                             # 다시 접속해야 적용됨
```

확인: `docker compose version`

## 6. 코드 받고 실행

```bash
git clone https://github.com/<계정>/weather-alert-server.git
cd weather-alert-server/deploy
cp .env.example .env
nano .env        # DOMAIN, DB_PASSWORD, MYSQL_ROOT_PASSWORD, JWT_SECRET, KMA_SERVICE_KEY 채우기
```

비밀번호/키는 서버에서 바로 만들면 편하다:

```bash
openssl rand -base64 24   # DB_PASSWORD, MYSQL_ROOT_PASSWORD
openssl rand -base64 48   # JWT_SECRET
```

실행 (처음엔 이미지 빌드 때문에 몇 분 걸린다):

```bash
docker compose up -d --build
docker compose ps                 # 3개 모두 running(mysql은 healthy)
docker compose logs -f app        # "Started WeatherAlertApplication" 확인, Ctrl+C로 빠져나옴
docker compose logs caddy | grep -i certificate   # 인증서 발급 확인
```

확인: 브라우저에서 `https://<도메인>` → 홈 화면, `https://<도메인>/actuator/health` → `{"status":"UP"}`

> 비공개(private) 저장소면 `git clone` 시 GitHub 사용자명과 **Personal Access Token**(비밀번호 대신)을 입력한다.

## 7. 업데이트 (코드를 고친 뒤)

```bash
bash ~/weather-alert-server/deploy/update.sh
```

- DB 스키마를 바꿨다면 `src/main/resources/db/migration/V4__설명.sql` 같은 **새 마이그레이션 파일**을 함께 커밋한다.
  앱이 시작할 때 Flyway가 자동으로 적용한다. (이미 적용된 V1, V2, V3 파일은 절대 고치지 않는다)

## 7-1. 자동 배포 (GitHub Actions)

`main`에 push하면 GitHub가 **테스트 → 서버 업데이트 → 사이트 확인**을 대신 한다. (`.github/workflows/deploy.yml`)

- 테스트가 실패하면 배포하지 않고, 이미지 빌드가 실패하면 실행 중이던 앱이 그대로 유지된다.
- 문서(`docs/`, `*.md`)만 바꾼 push는 배포하지 않는다.
- 앱만 다시 빌드한다. `deploy/docker-compose.yml`의 mysql/caddy나 `Caddyfile`을 바꿨다면 서버에서 직접 `docker compose up -d`(Caddyfile은 `docker compose restart caddy`)를 실행한다.

### 처음 한 번 설정

1. **배포 전용 키 만들기** (내 PC, PowerShell). 내 접속용 키를 GitHub에 올리지 않기 위해 따로 만든다.

   ```powershell
   ssh-keygen -t ed25519 -f "$HOME\.ssh\weather-deploy" -N '""' -C "github-actions"
   ```

2. **서버에 공개 키 등록**. `command=`를 걸어 두면 이 키로는 업데이트 스크립트만 실행할 수 있다. (키가 새어도 서버 안을 볼 수 없다)

   ```bash
   read -r KEY      # 실행 후 weather-deploy.pub의 한 줄을 붙여넣고 Enter
   echo "command=\"bash /home/ubuntu/weather-alert-server/deploy/update.sh\",restrict $KEY" >> ~/.ssh/authorized_keys
   ```

3. **GitHub Secrets 등록**: 저장소 → Settings → Secrets and variables → Actions → New repository secret

   | 이름 | 값 |
   |---|---|
   | `DEPLOY_HOST` | 도메인 (`https://` 없이) |
   | `DEPLOY_SSH_KEY` | `weather-deploy` 파일(개인 키)의 전체 내용 |
   | `DEPLOY_KNOWN_HOSTS` | 아래 명령을 **서버에서** 실행해 나온 한 줄 |

   ```bash
   echo "<도메인> $(cut -d' ' -f1,2 /etc/ssh/ssh_host_ed25519_key.pub)"
   ```

   (Windows에 들어 있는 `ssh-keyscan`은 `unsupported KEX method` 오류로 실패할 수 있어 쓰지 않는다)

4. GitHub → Actions → test-and-deploy → **Run workflow**로 시험한다.

> 저장소가 공개이면 Actions 로그도 공개된다. 로그에 시크릿이나 앱 로그를 출력하지 않는다.
> 서버를 새로 만들면 `DEPLOY_KNOWN_HOSTS`도 다시 등록한다.

## 7-2. 앱 푸시 키 올리기 (Firebase, Phase 8)

푸시를 보내려면 Firebase **서비스 계정 키**(JSON)가 서버에 있어야 한다. 키가 없어도 서버는 정상으로 켜지고, 앱 푸시 알림만 실패로 기록된다.
즉 코드를 먼저 배포하고 키를 나중에 올려도 된다.

1. **서버에서** 폴더를 만든다. 이미 있으면 주인만 바꾼다. (먼저 배포했다면 Docker가 root 소유로 만들어 두었다)

   ```bash
   mkdir -p ~/weather-alert-server/deploy/secrets
   sudo chown ubuntu:ubuntu ~/weather-alert-server/deploy/secrets
   ```

2. **내 PC에서** (PowerShell) 키를 올린다. 서버의 파일 이름은 `firebase-service-account.json` 그대로여야 한다.

   ```powershell
   scp -i C:\경로\ssh-key.key C:\dev\weather-alert\secrets\firebase-service-account.json ubuntu@<공인IP>:weather-alert-server/deploy/secrets/
   ```

3. **서버에서** 앱(컨테이너 안의 `app` 사용자)만 읽을 수 있게 하고 다시 시작한다.

   ```bash
   cd ~/weather-alert-server/deploy
   sudo chown "$(docker compose exec -T app id -u)" secrets/firebase-service-account.json
   sudo chmod 400 secrets/firebase-service-account.json
   docker compose restart app
   docker compose logs app | grep "푸시"
   ```

   마지막 줄에 `FCM 발송 준비 완료`가 나오면 성공이다. `읽지 못해`가 나오면 3번의 권한을, `파일이 없어`가 나오면 파일 이름과 위치를 확인한다.
   나중에 키를 바꿀 때는 `sudo rm secrets/firebase-service-account.json`으로 옛 파일을 지우고 2번부터 다시 한다.

- 키 내용을 화면에 출력하거나(`cat`) 채팅·이슈에 붙여넣지 않는다. 이 키가 있으면 누구나 내 앱 사용자에게 푸시를 보낼 수 있다.
- `secrets/`는 `.gitignore`와 `.dockerignore`에 있어서 저장소와 이미지에 들어가지 않는다.
- 키가 샜다면 Google Cloud 콘솔 → IAM → 서비스 계정 → 키에서 **삭제**하고 새로 만들어 다시 올린다.

## 8. 백업 (MySQL)

```bash
mkdir -p ~/backup
docker compose exec -T mysql sh -c 'mysqldump -u root -p"$MYSQL_ROOT_PASSWORD" weather_alert' \
  | gzip > ~/backup/weather_alert_$(date +%F).sql.gz
```

매일 자동으로 하려면 `crontab -e`에 위 명령을 등록한다. 서버가 사라지면 백업도 사라지므로, 가끔은 내 PC로 내려받아 둔다 (`scp`).

## 9. 메모리가 작은 서버 (E2.1.Micro, 1GB)

MySQL + JVM에 1GB는 빠듯하다. 스왑 2GB를 만든다:

```bash
sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile
sudo mkswap /swapfile && sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
```

## 10. 주의할 점

- **유휴 인스턴스 회수**: Oracle은 오랫동안 CPU·네트워크 사용률이 매우 낮은 Always Free 인스턴스를 회수할 수 있다고 안내한다.
  알림 스케줄러가 매분 돌지만 사용량은 적으므로, Oracle에서 안내 메일이 오면 정책을 확인한다.
- `.env`에는 시크릿이 있으니 git에 올리지 않는다 (`.gitignore`에 포함). `chmod 600 .env` 권장.
- `docker compose down -v`는 **DB 데이터까지 삭제**한다. 평소에는 `-v` 없이 쓴다.
- `caddy-data` 볼륨을 지우면 인증서를 다시 발급받는다. 짧은 시간에 반복하면 Let's Encrypt 발급 횟수 제한에 걸린다.
- 앱/MySQL 포트는 외부에 열지 않는다. DB를 들여다볼 때는 서버 안에서 `docker compose exec mysql mysql -u weather -p weather_alert`.

## 11. 안드로이드 앱 연결 (Phase 8)

- 앱의 서버 주소를 `https://<도메인>` 으로 설정한다 (에뮬레이터 개발 중에는 `http://10.0.2.2:8080`).
- 배포는 우선 APK 파일 직접 설치. Google Play 출시는 등록비(1회 25달러)와 비공개 테스트 조건이 있다.
