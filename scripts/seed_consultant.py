"""Seed a sample consultant (expert) into the LOCAL stack through the real API.

Signs in by OTP (code read from the api container's [DEV SMS] log line), picks the EXPERT role,
saves a full profile, uploads two verification documents and submits for review, so the expert
shows up in the admin portal's verification queue.

Usage (stack must be running: docker compose --profile api up -d):
    python scripts/seed_consultant.py [--mobile 9876500001] [--name "Dr. Asha Patil"]
"""
import argparse
import json
import re
import subprocess
import time
import urllib.parse
import urllib.request
import uuid

API = "http://localhost:8080/api/v1"


def call(method, path, body=None, token=None, raw_url=None, data=None, headers=None):
    url = raw_url or API + path
    hdrs = dict(headers or {})
    if body is not None:
        data = json.dumps(body).encode()
        hdrs["Content-Type"] = "application/json"
    if token:
        hdrs["Authorization"] = "Bearer " + token
    req = urllib.request.Request(url, data=data, method=method, headers=hdrs)
    try:
        with urllib.request.urlopen(req, timeout=240) as r:
            text = r.read().decode() or "null"
            return json.loads(text) if "json" in (r.headers.get("Content-Type") or "") else text
    except urllib.error.HTTPError as e:
        raise SystemExit(f"{method} {url} -> {e.code}: {e.read().decode()[:500]}")


def latest_otp(since):
    out = subprocess.run(["docker", "logs", "--since", since, "agrixpert-api-api-1"],
                         capture_output=True, text=True, encoding="utf-8", errors="replace")
    codes = re.findall(r"\[DEV SMS\] OTP for .* is (\d{6})", out.stdout + out.stderr)
    return codes[-1] if codes else None


def upload(token, purpose, content_type, payload):
    p = call("POST", "/uploads/presign", {"purpose": purpose, "contentType": content_type,
                                          "sizeBytes": len(payload)}, token)
    hdrs = dict(p.get("headers") or {})
    hdrs.setdefault("Content-Type", content_type)
    # The URL points at S3_PUBLIC_ENDPOINT (the PC's Wi-Fi IP, for phones); from this PC go via
    # localhost but keep the signed Host header.
    parts = urllib.parse.urlsplit(p["uploadUrl"])
    url = p["uploadUrl"]
    if parts.port == 9090:
        hdrs["Host"] = parts.netloc
        url = urllib.parse.urlunsplit(parts._replace(netloc="localhost:9090"))
    print("    upload ->", url.split("?")[0])
    call(p.get("method", "PUT"), None, raw_url=url, data=payload, headers=hdrs)
    return p["uploadId"]


PDF = (b"%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n2 0 obj<</Type/Pages/Kids[]/Count 0>>"
       b"endobj\ntrailer<</Root 1 0 R>>\n%%EOF\n")

# approve=True -> admin verifies them (listed for farmers); False -> left PENDING (admin queue).
EXPERTS = [
    dict(mobile="9876500001", name="Dr. Asha Patil", email="asha.patil@example.com", years=12,
         org="Krishi Vigyan Kendra, Baramati", state="Maharashtra", district="Pune", langs=["en", "hi"],
         specs=["SOIL_SCIENCE", "AGRONOMY", "ORGANIC_FARMING"], crops=4, approve=True,
         bio="Agronomist with 12 years of field work on soil health and integrated nutrient management "
             "for cotton, soybean and wheat growers. Helps farmers read soil test reports and plan "
             "fertiliser schedules.",
         quals=[("M.Sc. (Agri) Soil Science", "MPKV Rahuri", 2012), ("B.Sc. Agriculture", "College of Agriculture, Pune", 2010)]),
    dict(mobile="9876500002", name="Rajesh Kumar Singh", email="rajesh.singh@example.com", years=18,
         org="ICAR - Indian Agricultural Research Institute", state="Uttar Pradesh", district="Varanasi",
         langs=["hi", "en"], specs=["PLANT_PATHOLOGY", "ENTOMOLOGY"], crops=3, approve=True,
         bio="Plant protection specialist. 18 years diagnosing fungal and viral diseases and pest "
             "outbreaks in paddy, wheat and vegetables; advises on safe, low-cost spray schedules.",
         quals=[("Ph.D. Plant Pathology", "Banaras Hindu University", 2007)]),
    dict(mobile="9876500003", name="Meena Sharma", email="meena.sharma@example.com", years=7,
         org="", state="Rajasthan", district="Jaipur", langs=["hi"],
         specs=["WATER_MANAGEMENT", "HORTICULTURE"], crops=2, approve=True,
         bio="Drip and sprinkler irrigation consultant for fruit and vegetable growers in dry regions. "
             "Designs water-saving schedules and helps with micro-irrigation subsidy paperwork.",
         quals=[("B.Tech. Agricultural Engineering", "MPUAT Udaipur", 2017)]),
    dict(mobile="9876500004", name="Suresh Reddy", email="suresh.reddy@example.com", years=9,
         org="Telangana Seed Growers Cooperative", state="Telangana", district="Warangal", langs=["en"],
         specs=["SEED_SCIENCE", "POST_HARVEST"], crops=3, approve=False,
         bio="Seed production and storage advisor. Helps farmers choose certified varieties and cut "
             "post-harvest losses with better drying and storage.",
         quals=[("M.Sc. Seed Science and Technology", "PJTSAU Hyderabad", 2015)]),
    dict(mobile="9876500005", name="Kavita Deshmukh", email="kavita.d@example.com", years=4,
         org="", state="Maharashtra", district="Nashik", langs=["en", "hi"],
         specs=["HORTICULTURE", "WEED_SCIENCE"], crops=2, approve=False,
         bio="Grape and onion horticulturist. Advises on canopy management, weed control and "
             "export-quality grading for Nashik growers.",
         quals=[("B.Sc. Horticulture", "MPKV Rahuri", 2020)]),
]


def otp_login(mobile):
    device = "seed-" + uuid.uuid4().hex[:8]
    since = time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime(time.time() - 2))
    call("POST", "/auth/otp/request", {"mobile": mobile, "deviceId": device})
    for _ in range(20):
        code = latest_otp(since)
        if code:
            break
        time.sleep(0.5)
    else:
        raise SystemExit("No [DEV SMS] OTP found in api logs")
    return call("POST", "/auth/otp/verify", {"mobile": mobile, "code": code, "deviceId": device,
                                            "deviceName": "seed script", "language": "en"})


def seed_expert(e, specs, crops):
    tok = otp_login(e["mobile"])
    token = tok["accessToken"]
    if tok.get("role") is None:
        call("POST", "/me/role", {"role": "EXPERT"}, token)
        tok = call("POST", "/auth/refresh", {"refreshToken": tok["refreshToken"]})
        token = tok["accessToken"]
    elif tok["role"] != "EXPERT":
        print(f"  skip {e['mobile']}: already a {tok['role']}")
        return None
    existing = call("GET", "/experts/me", token=token)
    if existing and existing.get("status") not in (None, "DRAFT"):
        print(f"  {e['name']}: already {existing['status']}")
        if existing["status"] in ("PENDING", "UNDER_REVIEW"):
            return existing["profile"]["id"], [d["id"] for d in existing["documents"]], existing["status"]
        return None
    call("PUT", "/experts/me/profile", {
        "name": e["name"], "email": e["email"], "yearsExperience": e["years"], "bio": e["bio"],
        "organization": e["org"] or None, "state": e["state"], "district": e["district"],
        "languages": e["langs"],
        "specializationIds": [specs[c] for c in e["specs"]],
        "cropIds": crops[:e["crops"]],
        "qualifications": [{"degree": d, "institution": i, "yearCompleted": y} for d, i, y in e["quals"]],
    }, token)
    have = {d["type"] for d in (call("GET", "/experts/me", token=token) or {}).get("documents") or []}
    for doc_type in ("GOVERNMENT_ID", "EDUCATION"):
        if doc_type not in have:
            up = upload(token, "EXPERT_DOCUMENT", "application/pdf", PDF)
            call("POST", "/experts/me/documents", {"uploadId": up, "type": doc_type}, token)
    res = call("POST", "/experts/me/submit", token=token)
    docs = [d["id"] for d in res.get("documents") or []]
    print(f"  {e['name']}: submitted ({res.get('status')})")
    return (res.get("profile") or {}).get("id"), docs, res.get("status")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--admin-email", default="admin@agrixpert.local")
    ap.add_argument("--admin-password", default="local-admin-password")
    a = ap.parse_args()

    boot = otp_login("9876500099")  # any signed-in user can read master data
    specs = {s["code"]: s["id"] for s in _items(call("GET", "/specializations", token=boot["accessToken"]))}
    crops = [c["id"] for c in _items(call("GET", "/crops", token=boot["accessToken"]))]

    admin = call("POST", "/admin/auth/login", {"email": a.admin_email, "password": a.admin_password})
    admin_token = (admin.get("tokens") or {}).get("accessToken")
    if not admin_token:
        print("admin sign-in needs TOTP; experts will be left PENDING")

    for e in EXPERTS:
        r = seed_expert(e, specs, crops)
        if r and e["approve"] and admin_token:
            expert_id, docs, status = r
            if status == "PENDING":
                call("POST", f"/admin/experts/{expert_id}/review", {"action": "START_REVIEW"}, admin_token)
            call("POST", f"/admin/experts/{expert_id}/review",
                 {"action": "APPROVE", "reason": "Seed data", "checkedDocumentIds": docs}, admin_token)
            print(f"  {e['name']}: VERIFIED")


def _items(x):
    return x.get("items", x.get("content", x)) if isinstance(x, dict) else x


if __name__ == "__main__":
    main()
