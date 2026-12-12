#!/usr/bin/env bash
# 서버 업데이트: 최신 코드를 받아 앱만 다시 빌드하고 실행한다.
#   직접 실행:   bash ~/weather-alert-server/deploy/update.sh
#   자동 실행:   GitHub Actions (.github/workflows/deploy.yml)
# 빌드에 실패하면 실행 중이던 앱은 그대로 유지된다. DB와 .env는 건드리지 않는다.
set -euo pipefail

# git pull이 실행 중인 이 파일을 바꿔도 안전하도록, 함수로 감싸 전체를 먼저 읽게 한다
main() {
	cd "$(dirname "${BASH_SOURCE[0]}")"

	# 동시에 두 번 실행되지 않게 잠근다
	exec 9> /tmp/weather-alert-update.lock
	flock -n 9 || { echo "이미 업데이트가 진행 중입니다"; exit 1; }

	git pull --ff-only
	echo "배포할 버전: $(git log -1 --format='%h %s')"

	docker compose up -d --build app

	# 디스크가 차지 않게, 쓰지 않는 옛 이미지와 일주일 넘은 빌드 캐시를 지운다
	docker image prune -f > /dev/null
	docker builder prune -f --filter until=168h > /dev/null
	echo "업데이트 완료"
}

main "$@"
exit
