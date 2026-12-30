#!/usr/bin/env python3
"""Checks the logins in a running SAP Commerce, without an account at Google or Apple. For test systems only: it creates customers.

This script plays the provider: it has a key of its own and signs ID tokens. The shop must read the public key from here:

    easygooglelogin.clientId=check-client
    easygooglelogin.keysUrl=http://127.0.0.1:8097/keys
    easyapplelogin.clientId=check-client
    easyapplelogin.keysUrl=http://127.0.0.1:8097/keys

Take keysUrl out again afterwards. Whoever has the key behind it can sign in as anybody.

    CHECK_CUSTOMER=... CHECK_PASSWORD=... python3 checks/check_shop.py

CHECK_CUSTOMER is a test customer with a password and without a connected login. SHOP, SITE and STOREFRONT change the addresses.
"""
import base64, concurrent.futures, hashlib, http.cookiejar, http.server, json, os, re, secrets, ssl, subprocess, sys, tempfile, threading, time
import urllib.error, urllib.parse, urllib.request

SHOP = os.environ.get("SHOP", "https://localhost:9002")
SITE = os.environ.get("SITE", "electronics-spa")
STOREFRONT = os.environ.get("STOREFRONT", "http://localhost:4200")
CLIENT = os.environ.get("CLIENT", "mobile_android_public")
TLS = ssl._create_unverified_context()  # a test system has its own certificate
failed = []


def check(name, good, detail=""):
    print("ok  " if good else "FAIL", name, "" if good else detail)
    if not good:
        failed.append(name)


def b64(data):
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode()


class Key:
    def __init__(self):
        self.file = tempfile.NamedTemporaryFile(suffix=".pem")
        subprocess.run(["openssl", "genrsa", "-out", self.file.name, "2048"], check=True, capture_output=True)
        out = subprocess.run(["openssl", "rsa", "-in", self.file.name, "-noout", "-modulus"], check=True, capture_output=True, text=True).stdout
        self.n = b64(bytes.fromhex(out.strip().split("=")[1]))

    def sign(self, data):
        return subprocess.run(["openssl", "dgst", "-sha256", "-sign", self.file.name], input=data, check=True, capture_output=True).stdout


KEY, FOREIGN = Key(), Key()


class Keys(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        body = json.dumps({"keys": [{"kty": "RSA", "use": "sig", "alg": "RS256", "kid": "check-" + KEY.n[:8], "n": KEY.n, "e": "AQAB"}]}).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *args):
        pass


def token(secret, sub, email, key=KEY, provider="google", **changes):
    now = int(time.time())
    claims = {"iss": "https://accounts.google.com" if provider == "google" else "https://appleid.apple.com", "aud": "check-client", "sub": sub,
              "email": email, "email_verified": True, "given_name": "Check", "family_name": "Login",
              "nonce": hashlib.sha256(secret.encode()).hexdigest(), "iat": now, "exp": now + 3600, **changes}
    claims = {k: v for k, v in claims.items() if v is not None}
    head = b64(json.dumps({"alg": "RS256", "kid": "check-" + KEY.n[:8]}).encode()) + "." + b64(json.dumps(claims).encode())
    return head + "." + b64(key.sign(head.encode()))


def call(path, body=None, bearer=None):
    request = urllib.request.Request(f"{SHOP}/occ/v2/{SITE}{path}", json.dumps(body).encode() if body is not None else None,
                                     {"Content-Type": "application/json", **({"Authorization": "Bearer " + bearer} if bearer else {})})
    try:
        with urllib.request.urlopen(request, context=TLS, timeout=30) as answer:
            return answer.status, json.loads(answer.read() or b"{}")
    except urllib.error.HTTPError as e:
        text = e.read()
        return e.code, json.loads(text) if text[:1] == b"{" else {}


def login(sub, email, provider="google", extra=None, **changes):
    secret = secrets.token_urlsafe(32)
    return call("/easy/logins/token", {"provider": provider, "idToken": token(secret, sub, email, provider=provider, **changes), "secret": secret, **(extra or {})})


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None


def sign_in(user, password):
    """The way of the storefront: SAP's sign-in page, then a code, then the token of the customer. None if SAP refuses."""
    jar = http.cookiejar.CookieJar()
    web = urllib.request.build_opener(urllib.request.HTTPSHandler(context=TLS), urllib.request.HTTPCookieProcessor(jar), NoRedirect())

    def go(url, form=None):
        try:
            with web.open(urllib.request.Request(url, urllib.parse.urlencode(form).encode() if form else None,
                                                 {"Origin": STOREFRONT}), timeout=30) as answer:
                return answer.headers.get("Location"), answer.read().decode()
        except urllib.error.HTTPError as e:
            return e.headers.get("Location"), e.read().decode(errors="replace")

    server, verifier = SHOP + "/authorizationserver", secrets.token_urlsafe(48)
    authorize = server + "/oauth/authorize?" + urllib.parse.urlencode({
        "response_type": "code", "client_id": CLIENT, "redirect_uri": STOREFRONT, "state": "s",
        "code_challenge": b64(hashlib.sha256(verifier.encode()).digest()), "code_challenge_method": "S256"})
    go(authorize)
    csrf = json.loads(go(server + "/csrf")[1])
    place, _ = go(server + "/login", {"username": user, "password": password, csrf["parameterName"]: csrf["token"]})
    if not place or "error" in place:
        return None
    place, _ = go(urllib.parse.urljoin(server, place))
    code = re.search(r"[?&]code=([^&]+)", place or "")
    if not code:
        return None
    _, answer = go(server + "/oauth/token", {"grant_type": "authorization_code", "code": urllib.parse.unquote(code[1]), "redirect_uri": STOREFRONT,
                                             "client_id": CLIENT, "code_verifier": verifier})
    return json.loads(answer).get("access_token")


def who(user, password):
    bearer = sign_in(user, password)
    return call("/users/current?fields=FULL", bearer=bearer)[1] if bearer else None


def main():
    server = http.server.ThreadingHTTPServer(("127.0.0.1", 8097), Keys)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    run = secrets.token_hex(4)
    email, sub = f"login.{run}@example.com", "sub-" + run

    status, offered = call("/easy/logins")
    check("the site offers both logins", status == 200 and {l["id"] for l in offered.get("logins", [])} == {"google", "apple"}, offered)
    check("the offer holds nothing else", all(set(l) == {"id", "name", "clientId"} for l in offered.get("logins", [])), offered)

    status, first = login(sub, email)
    check("a new person gets a one-time token", status == 200 and first.get("status") == "OK", (status, first))
    check("a wrong code does not sign in", sign_in(first["tokenId"], "wrong") is None)
    person = who(first["tokenId"], first["tokenCode"])
    check("SAP signs the customer in", person and person.get("uid") == email, person)
    check("the name comes from the provider", person and (person.get("firstName"), person.get("lastName")) == ("Check", "Login"), person)
    check("the token works only once", sign_in(first["tokenId"], first["tokenCode"]) is None)

    _, again = login(sub, f"new.{run}@example.com")
    person2 = who(again["tokenId"], again["tokenCode"])
    check("the same person stays the same customer, also with a new address", person2 and person2["customerId"] == person["customerId"], person2)
    status, other = login("other-" + sub, email)
    check("another person with the same address does not get in", status == 200 and other == {"status": "CONNECT", "email": email}, (status, other))
    status, apple = login(sub, email, provider="apple", email_verified="true")
    check("the same id at Apple is another person", apple.get("status") == "CONNECT", (status, apple))

    status, apple = login("apple-" + run, f"apple.{run}@example.com", provider="apple", email_verified="true", given_name=None, family_name=None,
                          extra={"firstName": "Ann", "lastName": "<b>Lee"})
    person3 = who(apple["tokenId"], apple["tokenCode"]) if status == 200 else None
    check("Apple: the name comes from the browser, without signs of HTML", person3 and person3["firstName"] == "Ann" and "<" not in person3["name"], (apple, person3))

    with concurrent.futures.ThreadPoolExecutor(4) as pool:
        answers = list(pool.map(lambda _: login("race-" + run, f"race.{run}@example.com"), range(4)))
    ids = {who(a["tokenId"], a["tokenCode"])["customerId"] for _, a in answers if a.get("status") == "OK"}
    check("four first logins at once make one customer", len(ids) == 1 and all(a.get("status") == "OK" for _, a in answers), answers)

    now, name, address = int(time.time()), "bad-" + run, f"bad.{run}@example.com"
    for label, code, changes in (
            ("signed by somebody else", "REFUSED", {"key": FOREIGN}), ("for another shop", "REFUSED", {"aud": "other"}),
            ("of another issuer", "REFUSED", {"iss": "https://evil.example.com"}), ("that has expired", "REFUSED", {"exp": now - 300}),
            ("that is old", "REFUSED", {"iat": now - 900}), ("of another browser", "REFUSED", {"nonce": "other"}),
            ("of Apple as one of Google", "REFUSED", {"iss": "https://appleid.apple.com"}),
            ("with an unchecked address", "EMAIL_NOT_VERIFIED", {"email_verified": False}), ("without an address", "NO_EMAIL", {"email": None})):
        merged = {"email": address, **changes}
        status, answer = login(name, merged.pop("email"), **merged)
        check("refused: a token " + label, status >= 400 and answer.get("code") == code and "tokenId" not in answer, (status, answer))
    check("refused: an unknown provider", login(name, address, extra={"provider": "nobody"})[0] == 404)
    check("refused: an empty request", call("/easy/logins/token", {})[0] == 404)
    check("refused: a made-up one-time token", sign_in("<LGN[" + b64(os.urandom(32)) + "]>", "12345678") is None)

    customer, password = os.environ.get("CHECK_CUSTOMER"), os.environ.get("CHECK_PASSWORD")
    if customer and password:
        old = "old-" + run
        check("a password still signs in", (who(customer, password) or {}).get("uid") == customer)
        check("a wrong password does not", sign_in(customer, "wrong") is None)
        check("an account that exists is not joined by its address", login(old, customer)[1] == {"status": "CONNECT", "email": customer})
        status, answer = login(old, customer, extra={"password": "wrong"})
        check("nor with a wrong password", (status, answer.get("code")) == (403, "WRONG_PASSWORD"), (status, answer))
        status, answer = login(old, customer, extra={"password": password})
        check("the password connects it", answer.get("status") == "OK", (status, answer))
        person4 = who(answer["tokenId"], answer["tokenCode"]) if status == 200 else {}
        check("and signs in to that account", (person4 or {}).get("uid") == customer, person4)
        check("the next time no password is needed", login(old, customer)[1].get("status") == "OK")
        check("the password still works", bool(sign_in(customer, password)))
    else:
        print("--   CHECK_CUSTOMER is not set: accounts with a password were not checked")
    print(f"{len(failed)} failed" if failed else "all good")
    sys.exit(bool(failed))


main()
