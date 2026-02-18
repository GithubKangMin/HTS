.PHONY: backend frontend frontend-build frontend-lint backend-test compose-up compose-down

backend:
	cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./gradlew bootRun

backend-test:
	cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./gradlew test --no-daemon

frontend:
	cd frontend && npm run dev

frontend-build:
	cd frontend && npm run build

frontend-lint:
	cd frontend && npm run lint

compose-up:
	cd infra && docker compose up --build

compose-down:
	cd infra && docker compose down
