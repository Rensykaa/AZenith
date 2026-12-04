#!/bin/env bash
COMMIT_MESSAGE=$(printf "%s" "$COMMIT_MESSAGE" | tr -d "\`\\\\")

msg="*$TITLE*
\\#ci\\_$VERSION
\`\`\`
$COMMIT_MESSAGE
\`\`\`
[Commit]($COMMIT_URL)
[Workflow run]($RUN_URL)
"

file="$1"
thumbnail="$GITHUB_WORKSPACE/logo.jpg"

if [ ! -f "$file" ]; then
    echo "error: File not found" >&2
    exit 1
fi

curl -s --retry 3 --retry-delay 5 --retry-all-errors "https://api.telegram.org/bot$BOT_TOKEN/sendDocument" \
	-F document=@"$file" \
	--form-string chat_id="$CHAT_ID" \
	--form-string "disable_web_page_preview=true" \
	--form-string "parse_mode=markdownv2" \
	-F thumb=@"$thumbnail" \
	--form-string "caption=$msg"
