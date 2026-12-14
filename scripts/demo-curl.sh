#!/usr/bin/env bash
# End-to-end demonstration over real HTTP. Start the application first (it seeds CS101-F26,
# capacity 2; ana, ben, cara, dev eligible; eli not), then run: ./scripts/demo-curl.sh
# Restart the application to reset the in-memory state before running it again.
set -u
BASE="${BASE:-http://localhost:8080}/api/offerings/CS101-F26"
JSON='Content-Type: application/json'

step() { printf '\n### %s\n$ %s\n' "$1" "$2"; eval "$2"; echo; }

step "1. ana enrolls (seat free) -> 201 ENROLLED"           "curl -s -w ' [%{http_code}]' -X POST $BASE/enrollments -H '$JSON' -d '{\"learnerId\":\"ana\"}'"
step "2. ben enrolls -> 201 ENROLLED (now full)"            "curl -s -w ' [%{http_code}]' -X POST $BASE/enrollments -H '$JSON' -d '{\"learnerId\":\"ben\"}'"
step "3. cara requests when full -> 202 WAITLISTED"         "curl -s -w ' [%{http_code}]' -X POST $BASE/enrollments -H '$JSON' -d '{\"learnerId\":\"cara\"}'"
step "4. dev requests when full -> 202 WAITLISTED"          "curl -s -w ' [%{http_code}]' -X POST $BASE/enrollments -H '$JSON' -d '{\"learnerId\":\"dev\"}'"
step "5. cara again (duplicate) -> 409 ALREADY_WAITLISTED"  "curl -s -w ' [%{http_code}]' -X POST $BASE/enrollments -H '$JSON' -d '{\"learnerId\":\"cara\"}'"
step "6. eli lacks prerequisite -> 422 PREREQUISITE_NOT_MET" "curl -s -w ' [%{http_code}]' -X POST $BASE/enrollments -H '$JSON' -d '{\"learnerId\":\"eli\"}'"
step "7. blank learner id -> 400 VALIDATION_FAILED"         "curl -s -w ' [%{http_code}]' -X POST $BASE/enrollments -H '$JSON' -d '{\"learnerId\":\" \"}'"
step "8. malformed JSON -> 400 MALFORMED_REQUEST"           "curl -s -w ' [%{http_code}]' -X POST $BASE/enrollments -H '$JSON' -d '{\"learnerId\":'"
step "9. offering and waitlist"                              "curl -s $BASE; echo; curl -s $BASE/waitlist"
step "10. cara loses eligibility (stays in place)"           "curl -s -w ' [%{http_code}]' -X PUT $BASE/learners/cara/eligibility -H '$JSON' -d '{\"eligible\":false}'"
step "11. waitlist shows cara at position 1, eligible=false" "curl -s $BASE/waitlist"
step "12. ana drops -> cara skipped but kept, dev promoted"  "curl -s -w ' [%{http_code}]' -X DELETE $BASE/enrollments/ana"
step "13. ana drops again -> 409 NOT_ENROLLED"              "curl -s -w ' [%{http_code}]' -X DELETE $BASE/enrollments/ana"
step "14. cara (waitlisted) drops -> 409 NOT_ENROLLED"      "curl -s -w ' [%{http_code}]' -X DELETE $BASE/enrollments/cara"
step "15. unknown learner -> 404 LEARNER_NOT_FOUND"         "curl -s -w ' [%{http_code}]' -X DELETE $BASE/enrollments/zoe"
step "16. unknown offering -> 404 OFFERING_NOT_FOUND"       "curl -s -w ' [%{http_code}]' ${BASE%/CS101-F26}/NOPE"
step "17. cara regains eligibility (no free seat yet)"       "curl -s -w ' [%{http_code}]' -X PUT $BASE/learners/cara/eligibility -H '$JSON' -d '{\"eligible\":true}'"
step "18. ben drops -> cara promoted with original priority" "curl -s -w ' [%{http_code}]' -X DELETE $BASE/enrollments/ben"
step "19. ana enrolls again after dropping -> 202 (full)"    "curl -s -w ' [%{http_code}]' -X POST $BASE/enrollments -H '$JSON' -d '{\"learnerId\":\"ana\"}'"
step "20. final offering and waitlist"                       "curl -s $BASE; echo; curl -s $BASE/waitlist"
