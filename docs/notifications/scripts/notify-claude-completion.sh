#!/bin/bash

################################################################################
# notify-claude-completion.sh
#
# Production-ready notification script for sending Claude Code task completion
# notifications to Daylink Android devices.
#
# Purpose: Send notification from Claude Code CLI when tasks are completed
# Flow: Script → Token validation → Backend API → FCM → Android Device → TTS
#
# Requirements:
# - CLI authenticated (tokens in ~/.daylink/settings.json)
# - Backend running on http://185.120.71.223:8000
# - Android app with registered FCM token
# - jq installed for JSON parsing
#
# Usage:
#   ./notify-claude-completion.sh "Task completed successfully"
#   ./notify-claude-completion.sh "Deployed to production" --verbose
#   ./notify-claude-completion.sh "Test message" --dry-run
################################################################################

set -eo pipefail  # Exit on error, don't hide errors in pipes

# ============================================================================
# CONFIGURATION
# ============================================================================

# Backend configuration (can be overridden via environment variables)
BACKEND_URL="${DAYLINK_BACKEND_URL:-http://185.120.71.223:8000}"
WORKSPACE_ID="${DAYLINK_WORKSPACE_ID:-33cf30cb-7fba-4d57-ac4c-a0be69d85d4c}"
SOURCE_CHANNEL="api"
SOURCE_APP="Claude Code"

# Settings file location
SETTINGS_FILE="${HOME}/.daylink/settings.json"

# Message constraints (from FR-034)
MIN_MESSAGE_LENGTH=1
MAX_MESSAGE_LENGTH=50000

# Rate limiting configuration
MAX_RETRIES=3
RETRY_BASE_DELAY=2  # seconds, will exponentially increase

# Terminal colors
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
CYAN='\033[0;36m'
NC='\033[0m' # No Color

# ============================================================================
# GLOBAL FLAGS
# ============================================================================

VERBOSE=false
DRY_RUN=false
MESSAGE=""

# ============================================================================
# HELPER FUNCTIONS
# ============================================================================

# Print colored messages
print_info() {
    echo -e "${BLUE}ℹ${NC} $1"
}

print_success() {
    echo -e "${GREEN}✓${NC} $1"
}

print_error() {
    echo -e "${RED}✗${NC} $1"
}

print_warning() {
    echo -e "${YELLOW}⚠${NC} $1"
}

print_debug() {
    if [ "$VERBOSE" = true ]; then
        echo -e "${CYAN}DEBUG:${NC} $1"
    fi
}

# Print usage information
usage() {
    cat << EOF
Usage: $0 [OPTIONS] MESSAGE

Send Claude Code task completion notifications to Daylink Android devices.

POSITIONAL ARGUMENTS:
    MESSAGE                 Task completion message to send (1-50,000 chars)

OPTIONS:
    -h, --help              Show this help message
    -v, --verbose           Enable verbose output with debug information
    -d, --dry-run           Show what would be sent without actually sending
    -b, --backend URL       Backend URL (default: http://185.120.71.223:8000)
    -w, --workspace ID      Workspace UUID (default: 33cf30cb-7fba-4d57-ac4c-a0be69d85d4c)

ENVIRONMENT VARIABLES:
    DAYLINK_BACKEND_URL     Override default backend URL
    DAYLINK_WORKSPACE_ID    Override default workspace UUID

EXAMPLES:
    # Simple notification
    $0 "Fixed authentication bug"

    # With verbose output
    $0 "Deployed to production" --verbose

    # Dry run to test without sending
    $0 "Test message" --dry-run

    # Custom backend
    $0 -b "http://localhost:8000" "Testing locally"

AUTHENTICATION:
    Script uses CLI settings from: ~/.daylink/settings.json

    If not authenticated, run:
        cd apps/cli && ./bin/cli login

    Token is automatically refreshed if expired.

NOTIFICATION FLOW:
    1. Validate message length (1-50,000 characters)
    2. Load JWT token from CLI settings
    3. Check token expiry and auto-refresh if needed
    4. Send POST request to backend API
    5. Backend creates encrypted notification in database
    6. Backend sends FCM push to all workspace devices
    7. Android receives, saves, displays, and reads via TTS

OUTPUT:
    - Notification ID (UUID of created notification)
    - Device count (number of devices that received FCM push)
    - FCM results (success/failure per device)

EXIT CODES:
    0   Success
    1   Invalid arguments or message
    2   Authentication error (token missing/invalid)
    3   Network/API error
    4   Rate limit exceeded
    5   Configuration error

EOF
}

# Check required dependencies
check_dependencies() {
    local missing_deps=()

    # Check for jq (JSON parsing)
    if ! command -v jq &> /dev/null; then
        missing_deps+=("jq")
    fi

    # Check for curl (HTTP requests)
    if ! command -v curl &> /dev/null; then
        missing_deps+=("curl")
    fi

    if [ ${#missing_deps[@]} -gt 0 ]; then
        print_error "Missing required dependencies: ${missing_deps[*]}"
        print_info "Install with: sudo apt install ${missing_deps[*]}"
        exit 5
    fi

    print_debug "All dependencies satisfied"
}

# Validate message length
validate_message() {
    local message="$1"
    local length=${#message}

    print_debug "Message length: $length characters"

    if [ $length -lt $MIN_MESSAGE_LENGTH ]; then
        print_error "Message is too short (minimum $MIN_MESSAGE_LENGTH character)"
        exit 1
    fi

    if [ $length -gt $MAX_MESSAGE_LENGTH ]; then
        print_warning "Message exceeds maximum length of $MAX_MESSAGE_LENGTH characters"
        print_info "Truncating message to $MAX_MESSAGE_LENGTH characters..."
        MESSAGE="${message:0:$MAX_MESSAGE_LENGTH}"
        print_debug "Truncated message: ${MESSAGE:0:100}..."
        return 0
    fi

    MESSAGE="$message"
    return 0
}

# Load CLI settings from ~/.daylink/settings.json
load_settings() {
    print_debug "Loading settings from: $SETTINGS_FILE"

    if [ ! -f "$SETTINGS_FILE" ]; then
        print_error "Settings file not found: $SETTINGS_FILE"
        print_info ""
        print_info "You need to authenticate with the CLI first:"
        print_info "  cd apps/cli && ./bin/cli login"
        print_info ""
        print_info "Or create the settings file manually with:"
        print_info "  mkdir -p ~/.daylink"
        print_info "  cat > ~/.daylink/settings.json << 'EOF'"
        print_info '  {'
        print_info '    "auth_url": "http://localhost:8001",'
        print_info '    "api_url": "http://localhost:8000",'
        print_info '    "access_token": "your-jwt-token",'
        print_info '    "refresh_token": "your-refresh-token",'
        print_info '    "token_expiry": "2025-12-01T00:00:00Z"'
        print_info '  }'
        print_info '  EOF'
        exit 2
    fi

    # Check if file is readable
    if [ ! -r "$SETTINGS_FILE" ]; then
        print_error "Settings file is not readable: $SETTINGS_FILE"
        print_info "Check file permissions: chmod 600 $SETTINGS_FILE"
        exit 2
    fi

    # Validate JSON syntax
    if ! jq empty "$SETTINGS_FILE" 2>/dev/null; then
        print_error "Settings file contains invalid JSON: $SETTINGS_FILE"
        print_info "Fix JSON syntax or delete and re-authenticate"
        exit 2
    fi

    print_debug "Settings file loaded successfully"
}

# Extract access token from settings
get_access_token() {
    local token=$(jq -r '.access_token // empty' "$SETTINGS_FILE" 2>/dev/null)

    if [ -z "$token" ] || [ "$token" = "null" ]; then
        print_error "No access token found in settings"
        print_info ""
        print_info "Authenticate with the CLI:"
        print_info "  cd apps/cli && ./bin/cli login"
        exit 2
    fi

    echo "$token"
}

# Extract refresh token from settings
get_refresh_token() {
    local token=$(jq -r '.refresh_token // empty' "$SETTINGS_FILE" 2>/dev/null)
    echo "$token"
}

# Extract token expiry from settings
get_token_expiry() {
    local expiry=$(jq -r '.token_expiry // empty' "$SETTINGS_FILE" 2>/dev/null)
    echo "$expiry"
}

# Check if access token is expired
is_token_expired() {
    local expiry=$(get_token_expiry)

    if [ -z "$expiry" ] || [ "$expiry" = "null" ]; then
        print_debug "No token expiry found, assuming expired"
        return 0  # Assume expired if no expiry
    fi

    # Convert ISO timestamp to Unix epoch
    local expiry_epoch=$(date -d "$expiry" +%s 2>/dev/null || echo "0")
    local now_epoch=$(date +%s)

    print_debug "Token expiry: $expiry (epoch: $expiry_epoch)"
    print_debug "Current time: $(date -Iseconds) (epoch: $now_epoch)"

    if [ $expiry_epoch -le $now_epoch ]; then
        print_debug "Token is expired"
        return 0  # Expired
    else
        local remaining=$((expiry_epoch - now_epoch))
        print_debug "Token is valid for $remaining more seconds"
        return 1  # Not expired
    fi
}

# Refresh access token using refresh token
refresh_access_token() {
    print_info "Access token is expired, refreshing..."

    local refresh_token=$(get_refresh_token)

    if [ -z "$refresh_token" ] || [ "$refresh_token" = "null" ]; then
        print_error "No refresh token available, cannot refresh"
        print_info "Please re-authenticate:"
        print_info "  cd apps/cli && ./bin/cli login"
        exit 2
    fi

    # Get auth URL from settings
    local auth_url=$(jq -r '.auth_url // "http://localhost:8001"' "$SETTINGS_FILE")

    print_debug "Refreshing token at: $auth_url/oauth2/token"

    # Request token refresh
    local response=$(curl -s -w "\n%{http_code}" \
        -X POST "$auth_url/oauth2/token" \
        -H "Content-Type: application/x-www-form-urlencoded" \
        -d "grant_type=refresh_token" \
        -d "refresh_token=$refresh_token" \
        -d "client_id=daylink-cli" \
        2>&1)

    local http_code=$(echo "$response" | tail -n1)
    local body=$(echo "$response" | sed '$d')

    if [ "$http_code" != "200" ]; then
        print_error "Failed to refresh token (HTTP $http_code)"
        print_debug "Response: $body"
        print_info "Please re-authenticate:"
        print_info "  cd apps/cli && ./bin/cli login"
        exit 2
    fi

    # Extract new tokens
    local new_access_token=$(echo "$body" | jq -r '.access_token // empty')
    local new_refresh_token=$(echo "$body" | jq -r '.refresh_token // empty')
    local expires_in=$(echo "$body" | jq -r '.expires_in // 3600')

    if [ -z "$new_access_token" ]; then
        print_error "Token refresh returned no access token"
        exit 2
    fi

    # Calculate new expiry
    local new_expiry=$(date -u -d "+${expires_in} seconds" +"%Y-%m-%dT%H:%M:%SZ")

    print_debug "New token expires at: $new_expiry"

    # Update settings file with new tokens
    local tmp_file=$(mktemp)
    jq --arg access "$new_access_token" \
       --arg refresh "$new_refresh_token" \
       --arg expiry "$new_expiry" \
       '.access_token = $access | .refresh_token = $refresh | .token_expiry = $expiry' \
       "$SETTINGS_FILE" > "$tmp_file"

    # Atomic move
    mv "$tmp_file" "$SETTINGS_FILE"
    chmod 600 "$SETTINGS_FILE"

    print_success "Access token refreshed successfully"
}

# Validate and refresh token if needed
validate_token() {
    load_settings

    local access_token=$(get_access_token)

    # Check if token is expired
    if is_token_expired; then
        refresh_access_token
    else
        print_debug "Access token is valid"
    fi
}

# Send notification to backend API with exponential backoff retry
send_notification() {
    local message="$1"
    local access_token=$(get_access_token)

    # URL encode the message
    local message_encoded=$(printf %s "$message" | jq -sRr @uri)

    local endpoint="${BACKEND_URL}/api/v1/workspaces/${WORKSPACE_ID}/notifications"

    print_info "Sending notification to backend..."
    print_debug "Endpoint: $endpoint"
    print_debug "Message: ${message:0:100}$([ ${#message} -gt 100 ] && echo '...')"
    print_debug "Authorization: Bearer ${access_token:0:20}..."

    if [ "$DRY_RUN" = true ]; then
        print_warning "DRY RUN MODE - Not actually sending notification"
        print_info ""
        print_info "Would send to: $endpoint"
        print_info "Workspace: $WORKSPACE_ID"
        print_info "Message: $message"
        print_info "Source: $SOURCE_APP"
        print_info "Channel: $SOURCE_CHANNEL"
        exit 0
    fi

    # Retry loop with exponential backoff
    local attempt=1
    while [ $attempt -le $MAX_RETRIES ]; do
        if [ $attempt -gt 1 ]; then
            local delay=$((RETRY_BASE_DELAY ** (attempt - 1)))
            print_warning "Retry attempt $attempt/$MAX_RETRIES in $delay seconds..."
            sleep $delay
        fi

        print_debug "Attempt $attempt: Sending POST request..."

        # Send request and capture response with HTTP code
        local response=$(curl -s -w "\n%{http_code}" \
            -X POST "$endpoint" \
            -H "Authorization: Bearer $access_token" \
            -H "Content-Type: application/json" \
            -d "$(jq -n \
                --arg msg "$message" \
                --arg channel "$SOURCE_CHANNEL" \
                --arg app "$SOURCE_APP" \
                '{message: $msg, source_channel: $channel, source_app: $app}')" \
            2>&1)

        local http_code=$(echo "$response" | tail -n1)
        local body=$(echo "$response" | sed '$d')

        print_debug "HTTP Status: $http_code"
        print_debug "Response body: $body"

        # Handle response based on status code
        case $http_code in
            201)
                # Success
                handle_success_response "$body"
                return 0
                ;;
            401)
                # Authentication error - try refreshing token once
                if [ $attempt -eq 1 ]; then
                    print_warning "Authentication failed, refreshing token..."
                    refresh_access_token
                    access_token=$(get_access_token)
                    attempt=$((attempt + 1))
                    continue
                else
                    print_error "Authentication failed (HTTP 401)"
                    print_info "Token refresh did not help. Please re-authenticate:"
                    print_info "  cd apps/cli && ./bin/cli login"
                    exit 2
                fi
                ;;
            403)
                # Forbidden - workspace membership issue
                print_error "Access denied (HTTP 403)"
                print_info "You are not a member of workspace: $WORKSPACE_ID"
                print_info ""
                print_info "Verify workspace ID with:"
                print_info "  cd apps/cli && ./bin/cli workspaces list"
                exit 2
                ;;
            404)
                # Not found - workspace doesn't exist
                print_error "Workspace not found (HTTP 404)"
                print_info "Workspace ID: $WORKSPACE_ID"
                print_info ""
                print_info "List available workspaces with:"
                print_info "  cd apps/cli && ./bin/cli workspaces list"
                exit 2
                ;;
            429)
                # Rate limited - exponential backoff
                print_warning "Rate limit exceeded (HTTP 429)"
                local retry_after=$(echo "$body" | jq -r '.retry_after // 60')
                print_info "Retry after: $retry_after seconds"

                if [ $attempt -lt $MAX_RETRIES ]; then
                    sleep $retry_after
                    attempt=$((attempt + 1))
                    continue
                else
                    print_error "Max retries exceeded after rate limiting"
                    exit 4
                fi
                ;;
            500|502|503|504)
                # Server errors - retry
                print_warning "Server error (HTTP $http_code)"
                if [ $attempt -lt $MAX_RETRIES ]; then
                    attempt=$((attempt + 1))
                    continue
                else
                    print_error "Backend server error after $MAX_RETRIES attempts"
                    print_info "Check backend status:"
                    print_info "  curl ${BACKEND_URL}/health"
                    exit 3
                fi
                ;;
            *)
                # Unknown error
                print_error "Unexpected HTTP status: $http_code"
                echo "$body" | jq '.' 2>/dev/null || echo "$body"
                exit 3
                ;;
        esac
    done

    print_error "Failed to send notification after $MAX_RETRIES attempts"
    exit 3
}

# Handle successful notification response
handle_success_response() {
    local response="$1"

    print_success "Notification sent successfully!"
    echo ""

    # Parse response with jq
    if command -v jq &> /dev/null; then
        # Pretty print full response in verbose mode
        if [ "$VERBOSE" = true ]; then
            print_info "Full response:"
            echo "$response" | jq '.'
            echo ""
        fi

        # Extract key information
        local notification_id=$(echo "$response" | jq -r '.id // empty')
        local workspace_id=$(echo "$response" | jq -r '.workspace_id // empty')
        local created_at=$(echo "$response" | jq -r '.created_at // empty')
        local filtering_status=$(echo "$response" | jq -r '.filtering_status // empty')

        # Display summary
        print_success "Notification ID: $notification_id"
        print_info "Workspace: $workspace_id"
        print_info "Created: $created_at"
        print_info "Status: $filtering_status"
        echo ""

        print_info "Expected results on Android device:"
        echo "  1. System notification appears in status bar"
        echo "  2. TTS voice reads message aloud (if headphones connected)"
        echo "  3. Notification appears in Daylink app → Notifications tab"
        echo ""

        print_info "Verify with Android logs:"
        echo "  adb logcat | grep -E 'FcmNotification|BackgroundTts|NotificationList'"
    else
        # Fallback if jq not available
        echo "$response"
    fi
}

# ============================================================================
# MAIN SCRIPT
# ============================================================================

main() {
    # Parse command line arguments
    while [[ $# -gt 0 ]]; do
        case $1 in
            -h|--help)
                usage
                exit 0
                ;;
            -v|--verbose)
                VERBOSE=true
                shift
                ;;
            -d|--dry-run)
                DRY_RUN=true
                shift
                ;;
            -b|--backend)
                BACKEND_URL="$2"
                shift 2
                ;;
            -w|--workspace)
                WORKSPACE_ID="$2"
                shift 2
                ;;
            -*)
                print_error "Unknown option: $1"
                echo ""
                usage
                exit 1
                ;;
            *)
                # First non-option argument is the message
                if [ -z "$MESSAGE" ]; then
                    MESSAGE="$1"
                else
                    # If message already set, append this argument with space
                    MESSAGE="$MESSAGE $1"
                fi
                shift
                ;;
        esac
    done

    # Check if message was provided
    if [ -z "$MESSAGE" ]; then
        print_error "No message provided"
        echo ""
        usage
        exit 1
    fi

    # Run pre-flight checks
    print_debug "Starting pre-flight checks..."
    check_dependencies
    validate_message "$MESSAGE"
    validate_token

    # Send the notification
    send_notification "$MESSAGE"
}

# Run main function with all arguments
main "$@"
