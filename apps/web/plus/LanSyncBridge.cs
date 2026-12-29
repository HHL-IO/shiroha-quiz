using System;
using System.Collections.Concurrent;
using System.Collections.Generic;
using System.IO;
using System.Net;
using System.Net.NetworkInformation;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Text;
using System.Threading;
using System.Web.Script.Serialization;

namespace ShirohaPlus
{
    public class LanSyncBridge
    {
        private const int MAX_PIN_ATTEMPTS = 5;
        private const int MAX_BODY_BYTES = 50 * 1024 * 1024;
        private const long MAX_TIMESTAMP_SKEW_MS = 120000L;
        private const long HEARTBEAT_TIMEOUT_MS = 6000L;
        private const int EXCHANGE_TIMEOUT_MS = 25000;
        private const long PEER_TTL_MS = 90000L;
        private const string MDNS_GROUP_IP = "224.0.0.251";
        private const int MDNS_PORT = 5353;
        private const string SERVICE_TYPE = "_shirohaquiz._tcp.local.";

        private static readonly object JsonLock = new object();
        private readonly object _configLock = new object();
        private readonly object _jobLock = new object();

        private volatile bool _running;
        private TcpListener _listener;
        private Thread _acceptThread;
        private UdpClient _mdnsUdp;
        private Thread _mdnsThread;
        private Thread _mdnsAnnounceThread;
        private volatile bool _mdnsRunning;

        private int _lanPort = -1;
        private string _lanIp = "";
        private string _deviceId = "";
        private string _deviceName = "Shiroha Web";
        private string _activePin = "";
        private long _pinExpiresAt = 0L;
        private string _contentHash = "";
        private int _bankCount = 0;
        private int _wrongCount = 0;
        private int _failedPinAttempts = 0;
        private long _lastBrowserHeartbeatMs = 0L;

        private readonly ConcurrentDictionary<string, string> _peerTokens = new ConcurrentDictionary<string, string>(StringComparer.Ordinal);
        private readonly ConcurrentQueue<Dictionary<string, object>> _pairedEvents = new ConcurrentQueue<Dictionary<string, object>>();
        private readonly List<ExchangeJob> _pendingJobs = new List<ExchangeJob>();
        private readonly ConcurrentDictionary<string, ExchangeJob> _jobsById = new ConcurrentDictionary<string, ExchangeJob>(StringComparer.Ordinal);
        private readonly ConcurrentDictionary<string, DiscoveredPeer> _discoveredPeers = new ConcurrentDictionary<string, DiscoveredPeer>(StringComparer.Ordinal);

        private class DiscoveredPeer
        {
            public string ServiceName;
            public string DeviceId;
            public string DeviceName;
            public string Host;
            public int Port;
            public long LastSeenAt;
        }

        private class ExchangeJob
        {
            public string JobId;
            public string PeerId;
            public byte[] IncomingBytes;
            public bool Dispatched;
            public byte[] MergedBytes;
            public string ContentHash;
            public string Summary;
            public string Error;
            public ManualResetEventSlim Done = new ManualResetEventSlim(false);
        }

        public int LanPort
        {
            get { return _lanPort; }
        }

        public string LanIp
        {
            get { return _lanIp; }
        }

        public bool IsRunning
        {
            get { return _running; }
        }

        public bool IsMdnsRunning
        {
            get { return _mdnsRunning; }
        }

        private static JavaScriptSerializer CreateSerializer()
        {
            JavaScriptSerializer js = new JavaScriptSerializer();
            js.MaxJsonLength = 32 * 1024 * 1024;
            return js;
        }

        private static long NowMs()
        {
            return (long)(DateTime.UtcNow - new DateTime(1970, 1, 1, 0, 0, 0, DateTimeKind.Utc)).TotalMilliseconds;
        }

        public static string Sha256Hex(byte[] bytes)
        {
            if (bytes == null) bytes = new byte[0];
            using (SHA256 sha = SHA256.Create())
            {
                return ToHexLower(sha.ComputeHash(bytes));
            }
        }

        public static string GenerateToken()
        {
            byte[] buf = new byte[32];
            using (RNGCryptoServiceProvider rng = new RNGCryptoServiceProvider())
            {
                rng.GetBytes(buf);
            }
            return ToHexLower(buf);
        }

        public static string SignRequest(string pairToken, string deviceId, string method, string path, long timestampMs, byte[] bodyBytes)
        {
            string bodyHash = Sha256Hex(bodyBytes);
            string canonical = (deviceId ?? "") + "\n" + (method ?? "").ToUpperInvariant() + "\n" + (path ?? "") + "\n" + timestampMs.ToString() + "\n" + bodyHash;
            byte[] keyBytes = Encoding.UTF8.GetBytes(pairToken ?? "");
            byte[] msgBytes = Encoding.UTF8.GetBytes(canonical);
            using (HMACSHA256 hmac = new HMACSHA256(keyBytes))
            {
                return ToHexLower(hmac.ComputeHash(msgBytes));
            }
        }

        public static bool VerifyRequest(string pairToken, string deviceId, string method, string path, string timestampHeader, string signatureHeader, byte[] bodyBytes, long nowMs)
        {
            if (string.IsNullOrEmpty(pairToken) || string.IsNullOrEmpty(deviceId)) return false;
            long ts;
            if (!long.TryParse(timestampHeader, out ts)) return false;
            if (string.IsNullOrEmpty(signatureHeader)) return false;
            string sig = signatureHeader.Trim().ToLowerInvariant();
            if (sig.Length != 64) return false;
            if (Math.Abs(nowMs - ts) > MAX_TIMESTAMP_SKEW_MS) return false;
            string expected = SignRequest(pairToken, deviceId, method, path, ts, bodyBytes);
            return ConstantTimeEquals(expected, sig);
        }

        public static bool ConstantTimeEquals(string a, string b)
        {
            byte[] ba = Encoding.UTF8.GetBytes(a ?? "");
            byte[] bb = Encoding.UTF8.GetBytes(b ?? "");
            if (ba.Length != bb.Length) return false;
            int diff = 0;
            for (int i = 0; i < ba.Length; i++)
            {
                diff |= (ba[i] ^ bb[i]);
            }
            return diff == 0;
        }

        private static string ToHexLower(byte[] bytes)
        {
            StringBuilder sb = new StringBuilder(bytes.Length * 2);
            for (int i = 0; i < bytes.Length; i++)
            {
                sb.Append(bytes[i].ToString("x2"));
            }
            return sb.ToString();
        }

        public static bool IsPrivateHost(string host)
        {
            if (string.IsNullOrEmpty(host)) return false;
            string clean = host.Trim();
            if (clean.StartsWith("[") && clean.EndsWith("]"))
            {
                clean = clean.Substring(1, clean.Length - 2);
            }
            IPAddress parsed;
            if (IPAddress.TryParse(clean, out parsed))
            {
                return IsPrivateAddress(parsed);
            }
            try
            {
                IPAddress[] addrs = Dns.GetHostAddresses(clean);
                if (addrs == null || addrs.Length == 0) return false;
                for (int i = 0; i < addrs.Length; i++)
                {
                    if (!IsPrivateAddress(addrs[i])) return false;
                }
                return true;
            }
            catch
            {
                return false;
            }
        }

        public static bool IsPrivateAddress(IPAddress addr)
        {
            if (addr == null) return false;
            if (IPAddress.IsLoopback(addr)) return true;
            if (addr.AddressFamily == AddressFamily.InterNetworkV6)
            {
                if (addr.IsIPv4MappedToIPv6)
                {
                    return IsPrivateAddress(addr.MapToIPv4());
                }
                byte[] b6 = addr.GetAddressBytes();
                if (b6.Length == 16)
                {
                    // fc00::/7 ULA
                    if ((b6[0] & 0xfe) == 0xfc) return true;
                    // fe80::/10 link-local
                    if (b6[0] == 0xfe && (b6[1] & 0xc0) == 0x80) return true;
                }
                return false;
            }
            if (addr.AddressFamily == AddressFamily.InterNetwork)
            {
                byte[] b = addr.GetAddressBytes();
                if (b.Length != 4) return false;
                if (b[0] == 10) return true;
                if (b[0] == 127) return true;
                if (b[0] == 172 && b[1] >= 16 && b[1] <= 31) return true;
                if (b[0] == 192 && b[1] == 168) return true;
                if (b[0] == 169 && b[1] == 254) return true;
            }
            return false;
        }

        public static string GetLocalLanIpv4()
        {
            string fallback = "";
            try
            {
                NetworkInterface[] interfaces = NetworkInterface.GetAllNetworkInterfaces();
                for (int i = 0; i < interfaces.Length; i++)
                {
                    NetworkInterface ni = interfaces[i];
                    if (ni.OperationalStatus != OperationalStatus.Up) continue;
                    if (ni.NetworkInterfaceType == NetworkInterfaceType.Loopback ||
                        ni.NetworkInterfaceType == NetworkInterfaceType.Tunnel) continue;
                    string name = (ni.Name + " " + ni.Description).ToLowerInvariant();
                    bool isVirtual = name.Contains("virtual") || name.Contains("vmware") || name.Contains("hyper-v") ||
                        name.Contains("vbox") || name.Contains("docker") || name.Contains("wsl") || name.Contains("tap") || name.Contains("tun");
                    bool preferred = !isVirtual && (ni.NetworkInterfaceType == NetworkInterfaceType.Wireless80211 ||
                        ni.NetworkInterfaceType == NetworkInterfaceType.Ethernet);
                    IPInterfaceProperties props = ni.GetIPProperties();
                    if (props == null) continue;
                    UnicastIPAddressInformationCollection addrs = props.UnicastAddresses;
                    for (int j = 0; j < addrs.Count; j++)
                    {
                        IPAddress ip = addrs[j].Address;
                        if (ip.AddressFamily != AddressFamily.InterNetwork) continue;
                        if (IPAddress.IsLoopback(ip)) continue;
                        byte[] b = ip.GetAddressBytes();
                        if (b[0] == 169 && b[1] == 254) continue;
                        if (!IsPrivateAddress(ip)) continue;
                        if (preferred) return ip.ToString();
                        if (string.IsNullOrEmpty(fallback)) fallback = ip.ToString();
                    }
                }
            }
            catch { }
            return fallback;
        }

        public int Start(int preferredPort)
        {
            if (_running) return _lanPort;
            _lanIp = GetLocalLanIpv4();
            try
            {
                _listener = new TcpListener(IPAddress.Any, preferredPort);
                _listener.Server.SetSocketOption(SocketOptionLevel.Socket, SocketOptionName.ReuseAddress, true);
                _listener.Start();
            }
            catch
            {
                _listener = new TcpListener(IPAddress.Any, 0);
                _listener.Start();
            }
            _lanPort = ((IPEndPoint)_listener.LocalEndpoint).Port;
            _running = true;

            _acceptThread = new Thread(AcceptLoop);
            _acceptThread.IsBackground = true;
            _acceptThread.Name = "ShirohaLanSyncAccept";
            _acceptThread.Start();

            StartMdns();
            return _lanPort;
        }

        public void Stop()
        {
            _running = false;
            _mdnsRunning = false;
            try { if (_listener != null) _listener.Stop(); } catch { }
            _listener = null;
            try { if (_mdnsUdp != null) _mdnsUdp.Close(); } catch { }
            _mdnsUdp = null;
            lock (_jobLock)
            {
                for (int i = 0; i < _pendingJobs.Count; i++)
                {
                    _pendingJobs[i].Error = "Server stopping";
                    _pendingJobs[i].Done.Set();
                }
                _pendingJobs.Clear();
            }
        }

        public string GetInfoJson()
        {
            _lanIp = GetLocalLanIpv4();
            long now = NowMs();
            List<Dictionary<string, object>> peers = new List<Dictionary<string, object>>();
            foreach (KeyValuePair<string, DiscoveredPeer> kv in _discoveredPeers)
            {
                DiscoveredPeer p = kv.Value;
                if (now - p.LastSeenAt > PEER_TTL_MS)
                {
                    DiscoveredPeer removed;
                    _discoveredPeers.TryRemove(kv.Key, out removed);
                    continue;
                }
                Dictionary<string, object> item = new Dictionary<string, object>();
                item["serviceName"] = p.ServiceName;
                item["deviceId"] = p.DeviceId;
                item["deviceName"] = p.DeviceName;
                item["host"] = p.Host;
                item["port"] = p.Port;
                item["lastSeenAt"] = p.LastSeenAt;
                peers.Add(item);
            }
            peers.Sort(delegate(Dictionary<string, object> a, Dictionary<string, object> b)
            {
                long ta = Convert.ToInt64(a["lastSeenAt"]);
                long tb = Convert.ToInt64(b["lastSeenAt"]);
                return tb.CompareTo(ta);
            });
            Dictionary<string, object> info = new Dictionary<string, object>();
            info["available"] = true;
            info["lanIp"] = _lanIp;
            info["lanPort"] = _lanPort;
            info["lanRunning"] = _running;
            info["mDnsRunning"] = _mdnsRunning;
            info["discoveredPeers"] = peers;
            return CreateSerializer().Serialize(info);
        }

        public string UpdateConfigJson(string json)
        {
            bool identityChanged = false;
            try
            {
                Dictionary<string, object> map = CreateSerializer().Deserialize<Dictionary<string, object>>(json ?? "{}");
                if (map != null)
                {
                    lock (_configLock)
                    {
                        if (map.ContainsKey("deviceId") && map["deviceId"] != null)
                        {
                            string nextId = map["deviceId"].ToString().Trim();
                            if (nextId != _deviceId && nextId.Length > 0)
                            {
                                _deviceId = nextId;
                                identityChanged = true;
                            }
                        }
                        if (map.ContainsKey("deviceName") && map["deviceName"] != null)
                        {
                            string nextName = map["deviceName"].ToString().Trim();
                            if (nextName.Length == 0) nextName = "Shiroha Web";
                            if (nextName != _deviceName)
                            {
                                _deviceName = nextName;
                                identityChanged = true;
                            }
                        }
                        if (map.ContainsKey("activePin") && map["activePin"] != null)
                        {
                            string nextPin = map["activePin"].ToString().Trim();
                            if (nextPin != _activePin)
                            {
                                _activePin = nextPin;
                                Interlocked.Exchange(ref _failedPinAttempts, 0);
                            }
                        }
                        if (map.ContainsKey("pinExpiresAt") && map["pinExpiresAt"] != null)
                        {
                            _pinExpiresAt = Convert.ToInt64(map["pinExpiresAt"]);
                        }
                        if (map.ContainsKey("contentHash") && map["contentHash"] != null)
                        {
                            _contentHash = map["contentHash"].ToString();
                        }
                        if (map.ContainsKey("bankCount") && map["bankCount"] != null)
                        {
                            _bankCount = Convert.ToInt32(map["bankCount"]);
                        }
                        if (map.ContainsKey("wrongCount") && map["wrongCount"] != null)
                        {
                            _wrongCount = Convert.ToInt32(map["wrongCount"]);
                        }
                        if (map.ContainsKey("peerTokens") && map["peerTokens"] is Dictionary<string, object>)
                        {
                            Dictionary<string, object> pt = (Dictionary<string, object>)map["peerTokens"];
                            _peerTokens.Clear();
                            foreach (KeyValuePair<string, object> kv in pt)
                            {
                                if (kv.Key != null && kv.Value != null)
                                {
                                    _peerTokens[kv.Key] = kv.Value.ToString();
                                }
                            }
                        }
                    }
                }
            }
            catch (Exception ex)
            {
                return "{\"ok\":false,\"error\":" + CreateSerializer().Serialize(ex.Message) + "}";
            }
            if (identityChanged)
            {
                SendMdnsAnnouncement();
            }
            return "{\"ok\":true}";
        }

        public string PollPendingJson()
        {
            Interlocked.Exchange(ref _lastBrowserHeartbeatMs, NowMs());
            List<Dictionary<string, object>> paired = new List<Dictionary<string, object>>();
            Dictionary<string, object> ev;
            while (_pairedEvents.TryDequeue(out ev))
            {
                paired.Add(ev);
            }
            Dictionary<string, object> pendingJob = null;
            lock (_jobLock)
            {
                for (int i = 0; i < _pendingJobs.Count; i++)
                {
                    ExchangeJob j = _pendingJobs[i];
                    if (!j.Dispatched && !j.Done.IsSet)
                    {
                        j.Dispatched = true;
                        pendingJob = new Dictionary<string, object>();
                        pendingJob["jobId"] = j.JobId;
                        pendingJob["peerId"] = j.PeerId;
                        pendingJob["byteLength"] = j.IncomingBytes == null ? 0 : j.IncomingBytes.Length;
                        break;
                    }
                }
            }
            Dictionary<string, object> res = new Dictionary<string, object>();
            res["pairedEvents"] = paired;
            res["pendingExchangeJob"] = pendingJob;
            return CreateSerializer().Serialize(res);
        }

        public byte[] GetJobBodyBytes(string jobId)
        {
            if (string.IsNullOrEmpty(jobId)) return null;
            ExchangeJob job;
            if (!_jobsById.TryGetValue(jobId, out job)) return null;
            return job.IncomingBytes;
        }

        public bool CompleteJob(string jobId, byte[] mergedZip, string contentHash, string summary, string error)
        {
            if (string.IsNullOrEmpty(jobId)) return false;
            ExchangeJob job;
            if (!_jobsById.TryGetValue(jobId, out job)) return false;
            job.MergedBytes = mergedZip;
            job.ContentHash = contentHash ?? "";
            job.Summary = summary ?? "";
            job.Error = error ?? "";
            if (!string.IsNullOrEmpty(contentHash))
            {
                lock (_configLock)
                {
                    _contentHash = contentHash;
                }
            }
            job.Done.Set();
            return true;
        }

        public void RefreshMdns()
        {
            _lanIp = GetLocalLanIpv4();
            SendMdnsQuery();
            SendMdnsAnnouncement();
        }

        private void AcceptLoop()
        {
            while (_running && _listener != null)
            {
                TcpClient client = null;
                try
                {
                    client = _listener.AcceptTcpClient();
                }
                catch
                {
                    break;
                }
                TcpClient captured = client;
                ThreadPool.QueueUserWorkItem(delegate(object state)
                {
                    HandleClient(captured);
                });
            }
        }

        private void HandleClient(TcpClient client)
        {
            using (client)
            {
                try
                {
                    client.ReceiveTimeout = 30000;
                    client.SendTimeout = 30000;
                    IPEndPoint remoteEp = client.Client.RemoteEndPoint as IPEndPoint;
                    IPAddress remoteAddr = remoteEp == null ? null : remoteEp.Address;
                    NetworkStream ns = client.GetStream();
                    if (remoteAddr == null || !IsPrivateAddress(remoteAddr))
                    {
                        WriteJson(ns, 403, "Forbidden", "{\"error\":\"LAN only\"}");
                        return;
                    }
                    HttpRequest req = ReadHttpRequest(ns);
                    if (req == null) return;
                    string remoteHost = remoteAddr.IsIPv4MappedToIPv6 ? remoteAddr.MapToIPv4().ToString() : remoteAddr.ToString();

                    if (req.Method == "GET" && req.Path == "/lan-sync/ping")
                    {
                        HandlePing(ns);
                    }
                    else if (req.Method == "POST" && req.Path == "/lan-sync/pair")
                    {
                        HandlePair(ns, req, remoteHost);
                    }
                    else if (req.Method == "GET" && req.Path == "/lan-sync/status")
                    {
                        HandleStatus(ns, req);
                    }
                    else if (req.Method == "POST" && req.Path == "/lan-sync/exchange")
                    {
                        HandleExchange(ns, req);
                    }
                    else
                    {
                        WriteJson(ns, 404, "Not Found", "{\"error\":\"Unknown endpoint\"}");
                    }
                }
                catch (Exception ex)
                {
                    try
                    {
                        NetworkStream ns = client.GetStream();
                        string msg = CreateSerializer().Serialize(ex.Message ?? "Server error");
                        WriteJson(ns, 500, "Internal Server Error", "{\"error\":" + msg + "}");
                    }
                    catch { }
                }
            }
        }

        private void HandlePing(NetworkStream ns)
        {
            string devId;
            string devName;
            lock (_configLock)
            {
                devId = _deviceId;
                devName = _deviceName;
            }
            Dictionary<string, object> body = new Dictionary<string, object>();
            body["app"] = "ShirohaQuiz";
            body["protocol"] = 1;
            body["deviceId"] = devId;
            body["deviceName"] = devName;
            WriteJson(ns, 200, "OK", CreateSerializer().Serialize(body));
        }

        private void HandlePair(NetworkStream ns, HttpRequest req, string remoteHost)
        {
            if (Volatile.Read(ref _failedPinAttempts) >= MAX_PIN_ATTEMPTS)
            {
                WriteJson(ns, 429, "Too Many Requests", "{\"error\":\"PIN 错误次数过多，请重新生成配对码\"}");
                return;
            }
            Dictionary<string, object> json = null;
            try
            {
                json = CreateSerializer().Deserialize<Dictionary<string, object>>(Encoding.UTF8.GetString(req.Body));
            }
            catch { }
            if (json == null)
            {
                WriteJson(ns, 400, "Bad Request", "{\"error\":\"Invalid JSON\"}");
                return;
            }
            string pin = json.ContainsKey("pin") && json["pin"] != null ? json["pin"].ToString().Trim() : "";
            string peerId = json.ContainsKey("deviceId") && json["deviceId"] != null ? json["deviceId"].ToString().Trim() : "";
            string peerName = json.ContainsKey("deviceName") && json["deviceName"] != null ? json["deviceName"].ToString().Trim() : "";
            if (peerName.Length == 0) peerName = "未知设备";
            int peerPort = 0;
            if (json.ContainsKey("port") && json["port"] != null)
            {
                int.TryParse(json["port"].ToString(), out peerPort);
            }
            if (peerId.Length == 0 || pin.Length == 0)
            {
                WriteJson(ns, 400, "Bad Request", "{\"error\":\"Missing deviceId or pin\"}");
                return;
            }
            string activePin;
            long expiresAt;
            string devId;
            string devName;
            lock (_configLock)
            {
                activePin = _activePin;
                expiresAt = _pinExpiresAt;
                devId = _deviceId;
                devName = _deviceName;
            }
            if (string.IsNullOrEmpty(activePin) || NowMs() > expiresAt || !ConstantTimeEquals(activePin, pin))
            {
                Interlocked.Increment(ref _failedPinAttempts);
                WriteJson(ns, 403, "Forbidden", "{\"error\":\"配对码错误或已过期\"}");
                return;
            }
            Interlocked.Exchange(ref _failedPinAttempts, 0);
            string token = GenerateToken();
            _peerTokens[peerId] = token;
            Dictionary<string, object> ev = new Dictionary<string, object>();
            ev["peerId"] = peerId;
            ev["peerName"] = peerName;
            ev["host"] = remoteHost;
            ev["port"] = peerPort;
            ev["pairToken"] = token;
            ev["pairedAt"] = NowMs();
            _pairedEvents.Enqueue(ev);

            Dictionary<string, object> resp = new Dictionary<string, object>();
            resp["deviceId"] = devId;
            resp["deviceName"] = devName;
            resp["pairToken"] = token;
            WriteJson(ns, 200, "OK", CreateSerializer().Serialize(resp));
        }

        private string Authenticate(HttpRequest req)
        {
            string peerId;
            if (!req.Headers.TryGetValue("x-shiroha-device-id", out peerId)) return null;
            peerId = (peerId ?? "").Trim();
            if (peerId.Length == 0) return null;
            string token;
            if (!_peerTokens.TryGetValue(peerId, out token)) return null;
            string tsHeader;
            string sigHeader;
            req.Headers.TryGetValue("x-shiroha-timestamp", out tsHeader);
            req.Headers.TryGetValue("x-shiroha-signature", out sigHeader);
            bool ok = VerifyRequest(token, peerId, req.Method, req.Path, tsHeader, sigHeader, req.Body, NowMs());
            return ok ? peerId : null;
        }

        private void HandleStatus(NetworkStream ns, HttpRequest req)
        {
            if (Authenticate(req) == null)
            {
                WriteJson(ns, 401, "Unauthorized", "{\"error\":\"Invalid signature\"}");
                return;
            }
            Dictionary<string, object> body = new Dictionary<string, object>();
            lock (_configLock)
            {
                body["deviceId"] = _deviceId;
                body["deviceName"] = _deviceName;
                body["contentHash"] = _contentHash;
                body["bankCount"] = _bankCount;
                body["wrongCount"] = _wrongCount;
            }
            body["updatedAt"] = NowMs();
            WriteJson(ns, 200, "OK", CreateSerializer().Serialize(body));
        }

        private void HandleExchange(NetworkStream ns, HttpRequest req)
        {
            string peerId = Authenticate(req);
            if (peerId == null)
            {
                WriteJson(ns, 401, "Unauthorized", "{\"error\":\"Invalid signature\"}");
                return;
            }
            long hb = Interlocked.Read(ref _lastBrowserHeartbeatMs);
            if (hb == 0L || NowMs() - hb > HEARTBEAT_TIMEOUT_MS)
            {
                WriteJson(ns, 503, "Service Unavailable", "{\"error\":\"请先在电脑浏览器中打开 Shiroha Quiz 页面\"}");
                return;
            }
            string jobId = Guid.NewGuid().ToString("N");
            ExchangeJob job = new ExchangeJob();
            job.JobId = jobId;
            job.PeerId = peerId;
            job.IncomingBytes = req.Body ?? new byte[0];
            _jobsById[jobId] = job;
            lock (_jobLock)
            {
                _pendingJobs.Add(job);
            }
            try
            {
                bool finished = job.Done.Wait(EXCHANGE_TIMEOUT_MS);
                if (!finished)
                {
                    WriteJson(ns, 504, "Gateway Timeout", "{\"error\":\"浏览器合并超时，请确认页面未卡顿\"}");
                    return;
                }
                if (!string.IsNullOrEmpty(job.Error))
                {
                    string errJson = "{\"error\":" + CreateSerializer().Serialize(job.Error) + "}";
                    WriteJson(ns, 500, "Internal Server Error", errJson);
                    return;
                }
                byte[] merged = job.MergedBytes ?? new byte[0];
                string devId;
                lock (_configLock) { devId = _deviceId; }
                string encodedSummary = Uri.EscapeDataString(job.Summary ?? "");
                Dictionary<string, string> headers = new Dictionary<string, string>();
                headers["X-Shiroha-Content-Hash"] = job.ContentHash ?? "";
                headers["X-Shiroha-Summary"] = encodedSummary;
                headers["X-Shiroha-Device-Id"] = devId ?? "";
                WriteBytes(ns, 200, "OK", "application/zip", merged, headers);
            }
            finally
            {
                ExchangeJob removed;
                _jobsById.TryRemove(jobId, out removed);
                lock (_jobLock)
                {
                    _pendingJobs.Remove(job);
                }
                job.Done.Dispose();
            }
        }

        private class HttpRequest
        {
            public string Method;
            public string Path;
            public Dictionary<string, string> Headers = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
            public byte[] Body = new byte[0];
        }

        private static HttpRequest ReadHttpRequest(NetworkStream ns)
        {
            string requestLine = ReadLineAscii(ns);
            if (string.IsNullOrEmpty(requestLine)) return null;
            string[] parts = requestLine.Split(' ');
            if (parts.Length < 2) throw new IOException("Bad request line");
            HttpRequest req = new HttpRequest();
            req.Method = parts[0].ToUpperInvariant();
            string rawPath = parts[1];
            int qIdx = rawPath.IndexOf('?');
            req.Path = qIdx >= 0 ? rawPath.Substring(0, qIdx) : rawPath;
            while (true)
            {
                string line = ReadLineAscii(ns);
                if (line == null || line.Length == 0) break;
                int colon = line.IndexOf(':');
                if (colon > 0)
                {
                    string key = line.Substring(0, colon).Trim().ToLowerInvariant();
                    string val = line.Substring(colon + 1).Trim();
                    req.Headers[key] = val;
                }
            }
            int contentLength = 0;
            string clHeader;
            if (req.Headers.TryGetValue("content-length", out clHeader))
            {
                if (!int.TryParse(clHeader, out contentLength)) contentLength = 0;
            }
            if (contentLength < 0 || contentLength > MAX_BODY_BYTES) throw new IOException("Payload too large");
            if (contentLength > 0)
            {
                byte[] body = new byte[contentLength];
                int offset = 0;
                while (offset < contentLength)
                {
                    int n = ns.Read(body, offset, contentLength - offset);
                    if (n <= 0) throw new IOException("Unexpected EOF");
                    offset += n;
                }
                req.Body = body;
            }
            return req;
        }

        private static string ReadLineAscii(Stream stream)
        {
            MemoryStream ms = new MemoryStream();
            while (true)
            {
                int b = stream.ReadByte();
                if (b < 0)
                {
                    return ms.Length == 0 ? null : Encoding.GetEncoding("ISO-8859-1").GetString(ms.ToArray());
                }
                if (b == '\n') break;
                if (b != '\r') ms.WriteByte((byte)b);
                if (ms.Length > 8192) throw new IOException("Header line too long");
            }
            return Encoding.GetEncoding("ISO-8859-1").GetString(ms.ToArray());
        }

        private static void WriteJson(NetworkStream ns, int code, string reason, string json)
        {
            WriteBytes(ns, code, reason, "application/json; charset=utf-8", Encoding.UTF8.GetBytes(json ?? "{}"), null);
        }

        private static void WriteBytes(NetworkStream ns, int code, string reason, string contentType, byte[] body, Dictionary<string, string> extraHeaders)
        {
            if (body == null) body = new byte[0];
            StringBuilder sb = new StringBuilder();
            sb.Append("HTTP/1.1 ").Append(code).Append(' ').Append(reason).Append("\r\n");
            sb.Append("Content-Type: ").Append(contentType).Append("\r\n");
            sb.Append("Content-Length: ").Append(body.Length).Append("\r\n");
            sb.Append("Connection: close\r\n");
            if (extraHeaders != null)
            {
                foreach (KeyValuePair<string, string> kv in extraHeaders)
                {
                    sb.Append(kv.Key).Append(": ").Append(kv.Value).Append("\r\n");
                }
            }
            sb.Append("\r\n");
            byte[] headerBytes = Encoding.GetEncoding("ISO-8859-1").GetBytes(sb.ToString());
            ns.Write(headerBytes, 0, headerBytes.Length);
            if (body.Length > 0) ns.Write(body, 0, body.Length);
            ns.Flush();
        }

        // -------------------- Lightweight mDNS --------------------

        private void StartMdns()
        {
            try
            {
                UdpClient udp = new UdpClient();
                udp.ExclusiveAddressUse = false;
                udp.Client.SetSocketOption(SocketOptionLevel.Socket, SocketOptionName.ReuseAddress, true);
                udp.Client.Bind(new IPEndPoint(IPAddress.Any, MDNS_PORT));
                udp.JoinMulticastGroup(IPAddress.Parse(MDNS_GROUP_IP));
                _mdnsUdp = udp;
                _mdnsRunning = true;

                _mdnsThread = new Thread(MdnsReceiveLoop);
                _mdnsThread.IsBackground = true;
                _mdnsThread.Name = "ShirohaLanMdnsRecv";
                _mdnsThread.Start();

                _mdnsAnnounceThread = new Thread(MdnsAnnounceLoop);
                _mdnsAnnounceThread.IsBackground = true;
                _mdnsAnnounceThread.Name = "ShirohaLanMdnsAnnounce";
                _mdnsAnnounceThread.Start();
            }
            catch
            {
                _mdnsRunning = false;
            }
        }

        private void MdnsAnnounceLoop()
        {
            try
            {
                SendMdnsAnnouncement();
                SendMdnsQuery();
                while (_mdnsRunning)
                {
                    Thread.Sleep(20000);
                    if (!_mdnsRunning) break;
                    SendMdnsQuery();
                    SendMdnsAnnouncement();
                }
            }
            catch { }
        }

        private void MdnsReceiveLoop()
        {
            IPEndPoint anyEp = new IPEndPoint(IPAddress.Any, 0);
            while (_mdnsRunning && _mdnsUdp != null)
            {
                try
                {
                    byte[] data = _mdnsUdp.Receive(ref anyEp);
                    if (data != null && data.Length >= 12)
                    {
                        HandleMdnsPacket(data, anyEp.Address);
                    }
                }
                catch
                {
                    if (!_mdnsRunning) break;
                }
            }
        }

        private void SendMdnsQuery()
        {
            UdpClient udp = _mdnsUdp;
            if (udp == null || !_mdnsRunning) return;
            try
            {
                MemoryStream ms = new MemoryStream();
                WriteU16(ms, 0); WriteU16(ms, 0);
                WriteU16(ms, 1); WriteU16(ms, 0); WriteU16(ms, 0); WriteU16(ms, 0);
                WriteDnsName(ms, SERVICE_TYPE);
                WriteU16(ms, 12); // PTR
                WriteU16(ms, 1);  // IN
                byte[] pkt = ms.ToArray();
                udp.Send(pkt, pkt.Length, new IPEndPoint(IPAddress.Parse(MDNS_GROUP_IP), MDNS_PORT));
            }
            catch { }
        }

        private void SendMdnsAnnouncement()
        {
            UdpClient udp = _mdnsUdp;
            if (udp == null || !_mdnsRunning || _lanPort <= 0) return;
            string devId;
            string devName;
            lock (_configLock)
            {
                devId = _deviceId;
                devName = _deviceName;
            }
            if (string.IsNullOrEmpty(devId)) return;
            string ipStr = GetLocalLanIpv4();
            if (string.IsNullOrEmpty(ipStr)) return;
            _lanIp = ipStr;
            IPAddress ip;
            if (!IPAddress.TryParse(ipStr, out ip) || ip.AddressFamily != AddressFamily.InterNetwork) return;

            try
            {
                string shortId = devId.Length > 6 ? devId.Substring(devId.Length - 6) : devId;
                string instanceName = "ShirohaQuiz-" + shortId + "." + SERVICE_TYPE;
                string hostName = "shiroha-" + shortId + ".local.";

                MemoryStream ms = new MemoryStream();
                WriteU16(ms, 0); WriteU16(ms, 0x8400); // QR + AA
                WriteU16(ms, 0); WriteU16(ms, 4); WriteU16(ms, 0); WriteU16(ms, 0);

                // PTR record
                WriteDnsName(ms, SERVICE_TYPE);
                WriteU16(ms, 12); WriteU16(ms, 1); WriteU32(ms, 120);
                MemoryStream ptrData = new MemoryStream();
                WriteDnsName(ptrData, instanceName);
                byte[] ptrBytes = ptrData.ToArray();
                WriteU16(ms, ptrBytes.Length);
                ms.Write(ptrBytes, 0, ptrBytes.Length);

                // SRV record
                WriteDnsName(ms, instanceName);
                WriteU16(ms, 33); WriteU16(ms, 0x8001); WriteU32(ms, 120);
                MemoryStream srvData = new MemoryStream();
                WriteU16(srvData, 0); WriteU16(srvData, 0); WriteU16(srvData, _lanPort);
                WriteDnsName(srvData, hostName);
                byte[] srvBytes = srvData.ToArray();
                WriteU16(ms, srvBytes.Length);
                ms.Write(srvBytes, 0, srvBytes.Length);

                // TXT record
                WriteDnsName(ms, instanceName);
                WriteU16(ms, 16); WriteU16(ms, 0x8001); WriteU32(ms, 120);
                MemoryStream txtData = new MemoryStream();
                WriteTxtString(txtData, "id=" + devId);
                string trimmedName = devName.Length > 24 ? devName.Substring(0, 24) : devName;
                WriteTxtString(txtData, "name=" + trimmedName);
                byte[] txtBytes = txtData.ToArray();
                WriteU16(ms, txtBytes.Length);
                ms.Write(txtBytes, 0, txtBytes.Length);

                // A record
                WriteDnsName(ms, hostName);
                WriteU16(ms, 1); WriteU16(ms, 0x8001); WriteU32(ms, 120);
                byte[] ipBytes = ip.GetAddressBytes();
                WriteU16(ms, ipBytes.Length);
                ms.Write(ipBytes, 0, ipBytes.Length);

                byte[] pkt = ms.ToArray();
                udp.Send(pkt, pkt.Length, new IPEndPoint(IPAddress.Parse(MDNS_GROUP_IP), MDNS_PORT));
            }
            catch { }
        }

        private void HandleMdnsPacket(byte[] data, IPAddress senderIp)
        {
            int flags = ReadU16(data, 2);
            int qdCount = ReadU16(data, 4);
            int anCount = ReadU16(data, 6);
            int nsCount = ReadU16(data, 8);
            int arCount = ReadU16(data, 10);
            int pos = 12;

            bool isQuery = (flags & 0x8000) == 0;
            bool asksForUs = false;

            for (int i = 0; i < qdCount; i++)
            {
                string qname = ReadDnsName(data, ref pos);
                if (pos + 4 > data.Length) return;
                int qtype = ReadU16(data, pos);
                pos += 4;
                if (isQuery && qname.ToLowerInvariant().Contains("_shirohaquiz._tcp") && (qtype == 12 || qtype == 255 || qtype == 33))
                {
                    asksForUs = true;
                }
            }
            if (asksForUs)
            {
                SendMdnsAnnouncement();
            }

            int totalRecords = anCount + nsCount + arCount;
            if (totalRecords <= 0) return;

            List<string> ptrInstances = new List<string>();
            Dictionary<string, KeyValuePair<string, int>> srvByInstance = new Dictionary<string, KeyValuePair<string, int>>(StringComparer.OrdinalIgnoreCase);
            Dictionary<string, Dictionary<string, string>> txtByInstance = new Dictionary<string, Dictionary<string, string>>(StringComparer.OrdinalIgnoreCase);
            Dictionary<string, string> ipByHost = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);

            for (int i = 0; i < totalRecords; i++)
            {
                if (pos >= data.Length) break;
                string rname = ReadDnsName(data, ref pos);
                if (pos + 10 > data.Length) break;
                int rtype = ReadU16(data, pos);
                int rlen = ReadU16(data, pos + 8);
                pos += 10;
                if (pos + rlen > data.Length) break;
                int rdataStart = pos;
                if (rtype == 12 && rname.ToLowerInvariant().Contains("_shirohaquiz._tcp"))
                {
                    int tmp = rdataStart;
                    string target = ReadDnsName(data, ref tmp);
                    if (!string.IsNullOrEmpty(target)) ptrInstances.Add(target);
                }
                else if (rtype == 33 && rlen >= 6)
                {
                    int port = ReadU16(data, rdataStart + 4);
                    int tmp = rdataStart + 6;
                    string targetHost = ReadDnsName(data, ref tmp);
                    if (port > 0 && !string.IsNullOrEmpty(targetHost))
                    {
                        srvByInstance[rname] = new KeyValuePair<string, int>(targetHost, port);
                    }
                }
                else if (rtype == 16)
                {
                    Dictionary<string, string> attrs = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
                    int tp = rdataStart;
                    int tend = rdataStart + rlen;
                    while (tp < tend)
                    {
                        int slen = data[tp++];
                        if (tp + slen > tend) break;
                        string kv = Encoding.UTF8.GetString(data, tp, slen);
                        tp += slen;
                        int eq = kv.IndexOf('=');
                        if (eq > 0)
                        {
                            attrs[kv.Substring(0, eq)] = kv.Substring(eq + 1);
                        }
                    }
                    txtByInstance[rname] = attrs;
                }
                else if (rtype == 1 && rlen == 4)
                {
                    string ipStr = data[rdataStart] + "." + data[rdataStart + 1] + "." + data[rdataStart + 2] + "." + data[rdataStart + 3];
                    ipByHost[rname] = ipStr;
                }
                pos = rdataStart + rlen;
            }

            string localId;
            lock (_configLock) { localId = _deviceId; }

            foreach (KeyValuePair<string, KeyValuePair<string, int>> kv in srvByInstance)
            {
                string inst = kv.Key;
                if (!inst.ToLowerInvariant().Contains("_shirohaquiz._tcp")) continue;
                string hostName = kv.Value.Key;
                int port = kv.Value.Value;
                string ipStr;
                if (!ipByHost.TryGetValue(hostName, out ipStr))
                {
                    if (senderIp != null && senderIp.AddressFamily == AddressFamily.InterNetwork && IsPrivateAddress(senderIp))
                    {
                        ipStr = senderIp.ToString();
                    }
                    else
                    {
                        continue;
                    }
                }
                string id = inst;
                string name = inst;
                Dictionary<string, string> attrs;
                if (txtByInstance.TryGetValue(inst, out attrs))
                {
                    string aId;
                    if (attrs.TryGetValue("id", out aId) && !string.IsNullOrEmpty(aId)) id = aId;
                    string aName;
                    if (attrs.TryGetValue("name", out aName) && !string.IsNullOrEmpty(aName)) name = aName;
                }
                int dotIdx = name.IndexOf('.');
                if (name == inst && dotIdx > 0) name = name.Substring(0, dotIdx);
                if (!string.IsNullOrEmpty(localId) && id == localId) continue;

                DiscoveredPeer dp = new DiscoveredPeer();
                dp.ServiceName = inst;
                dp.DeviceId = id;
                dp.DeviceName = name;
                dp.Host = ipStr;
                dp.Port = port;
                dp.LastSeenAt = NowMs();
                _discoveredPeers[id] = dp;
            }
        }

        private static void WriteU16(Stream ms, int val)
        {
            ms.WriteByte((byte)((val >> 8) & 255));
            ms.WriteByte((byte)(val & 255));
        }

        private static void WriteU32(Stream ms, long val)
        {
            ms.WriteByte((byte)((val >> 24) & 255));
            ms.WriteByte((byte)((val >> 16) & 255));
            ms.WriteByte((byte)((val >> 8) & 255));
            ms.WriteByte((byte)(val & 255));
        }

        private static int ReadU16(byte[] data, int idx)
        {
            if (idx + 1 >= data.Length) return 0;
            return ((data[idx] & 255) << 8) | (data[idx + 1] & 255);
        }

        private static void WriteDnsName(Stream ms, string name)
        {
            string[] labels = (name ?? "").TrimEnd('.').Split('.');
            for (int i = 0; i < labels.Length; i++)
            {
                byte[] b = Encoding.UTF8.GetBytes(labels[i]);
                if (b.Length == 0 || b.Length > 63) continue;
                ms.WriteByte((byte)b.Length);
                ms.Write(b, 0, b.Length);
            }
            ms.WriteByte(0);
        }

        private static void WriteTxtString(Stream ms, string txt)
        {
            byte[] b = Encoding.UTF8.GetBytes(txt ?? "");
            int len = b.Length > 255 ? 255 : b.Length;
            ms.WriteByte((byte)len);
            ms.Write(b, 0, len);
        }

        private static string ReadDnsName(byte[] data, ref int pos)
        {
            StringBuilder sb = new StringBuilder();
            int cur = pos;
            bool jumped = false;
            int guard = 0;
            while (cur < data.Length && guard++ < 64)
            {
                int len = data[cur] & 255;
                if (len == 0)
                {
                    if (!jumped) pos = cur + 1;
                    break;
                }
                if ((len & 0xc0) == 0xc0)
                {
                    if (cur + 1 >= data.Length) break;
                    int offset = ((len & 0x3f) << 8) | (data[cur + 1] & 255);
                    if (!jumped) pos = cur + 2;
                    cur = offset;
                    jumped = true;
                    continue;
                }
                cur++;
                if (cur + len > data.Length) break;
                if (sb.Length > 0) sb.Append('.');
                sb.Append(Encoding.UTF8.GetString(data, cur, len));
                cur += len;
                if (!jumped) pos = cur;
            }
            return sb.ToString();
        }

        // -------------------- Self Test --------------------

        public static string SelfTest()
        {
            if (!IsPrivateAddress(IPAddress.Parse("127.0.0.1"))) throw new Exception("127.0.0.1 should be private");
            if (!IsPrivateAddress(IPAddress.Parse("192.168.1.10"))) throw new Exception("192.168.1.10 should be private");
            if (IsPrivateAddress(IPAddress.Parse("8.8.8.8"))) throw new Exception("8.8.8.8 should NOT be private");

            byte[] body = Encoding.UTF8.GetBytes("hello");
            string token = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
            long ts = 1700000000000L;
            string sig = SignRequest(token, "dev-a", "POST", "/lan-sync/exchange", ts, body);
            if (!VerifyRequest(token, "dev-a", "POST", "/lan-sync/exchange", ts.ToString(), sig, body, ts + 5000L))
                throw new Exception("VerifyRequest failed");
            if (VerifyRequest(token, "dev-a", "POST", "/lan-sync/exchange", ts.ToString(), sig, body, ts + 130000L))
                throw new Exception("VerifyRequest should reject expired timestamp");

            LanSyncBridge bridge = new LanSyncBridge();
            int port = bridge.Start(0);
            try
            {
                bridge.UpdateConfigJson("{\"deviceId\":\"test-srv\",\"deviceName\":\"TestPC\",\"activePin\":\"123456\",\"pinExpiresAt\":" + (NowMs() + 60000L) + ",\"contentHash\":\"abc\",\"bankCount\":2,\"wrongCount\":1}");
                using (WebClient wc = new WebClient())
                {
                    string ping = wc.DownloadString("http://127.0.0.1:" + port + "/lan-sync/ping");
                    if (!ping.Contains("ShirohaQuiz")) throw new Exception("Ping mismatch: " + ping);
                    wc.Headers[HttpRequestHeader.ContentType] = "application/json";
                    string pairResp = wc.UploadString("http://127.0.0.1:" + port + "/lan-sync/pair", "POST", "{\"pin\":\"123456\",\"deviceId\":\"peer-1\",\"deviceName\":\"Phone\",\"port\":9999}");
                    Dictionary<string, object> pMap = CreateSerializer().Deserialize<Dictionary<string, object>>(pairResp);
                    string pToken = pMap["pairToken"].ToString();
                    long now = NowMs();
                    string sSig = SignRequest(pToken, "peer-1", "GET", "/lan-sync/status", now, new byte[0]);
                    WebClient wc2 = new WebClient();
                    wc2.Headers["X-Shiroha-Device-Id"] = "peer-1";
                    wc2.Headers["X-Shiroha-Timestamp"] = now.ToString();
                    wc2.Headers["X-Shiroha-Signature"] = sSig;
                    string statusResp = wc2.DownloadString("http://127.0.0.1:" + port + "/lan-sync/status");
                    if (!statusResp.Contains("\"contentHash\":\"abc\"")) throw new Exception("Status mismatch: " + statusResp);
                }
            }
            finally
            {
                bridge.Stop();
            }
            return "OK: LanSyncBridge self-test passed (vector=" + sig + ")";
        }
    }
}
