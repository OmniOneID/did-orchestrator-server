# Changelog

## [Released] (v3.0.0)

### 🚀 New Features
- Runs the OpenDID 3.0 server set, including the Proxy server (port 8097). `download.sh 3.0.0` also downloads `did-proxy-server-3.0.0.jar`
- `server.sh` builds and starts, stops, and checks the Orchestrator server, and `server.sh pull` updates its source
- Wallet generation errors have their own codes: 4002 (wallet already exists), 4003 (creation failed), 4004 (unsupported wallet name), 4005 (wallet not found)

### 🔧 Changes
- Server version 3.0.0 (`did-orchestrator-server-3.0.0.jar`). The default configuration runs the 3.0.0 server JARs
- Error responses include a `message` field and use the HTTP status of the error code
- The admin console lists the servers in the configuration and calls them services. API and Proxy have no wallet or DID document generation
- The admin console is built with react-router 7.18.7 and vite 8.4.4
- Updated the API document and installation guides to the 3.0.0 JAR names and the Proxy server
- The `V3.0.0` release includes `did-orchestrator-server-3.0.0.jar`, its SHA-256 checksum and the full commit list.

### 🐛 Bug Fixes
- Fixed Ledger Service startup reporting when the health check succeeds.
- Fixed Besu configuration generation on systems where `sh` uses Dash.
- Stop Ledger Service stops the Ledger Service process started from the configured JAR and port
- Wallet and key generation use each server's wallet folder and report the cause of failures
- Passwords are no longer written to the logs

## v2.0.1 (2025-12-18)

### 🚀 New Features
- Fixed Besu backward compatibility issues after the Ethereum Fusaka hardfork.


## v2.0.0 (2025-05-27)

### 🚀 New Features
- Server management console added for monitoring and controlling various services.

- Unified control over all services with Start All, Stop All, Status All, and Generate All operations.

- Support for selecting a trust repository, including Hyperledger Besu and Ledger Service Server, with full lifecycle management of those repositories and PostgreSQL (start, stop, status, reset).

- Individual server control enabled with start/stop, status checks, and direct access to Swagger and settings pages.

- Wallet creation supported for each entity via password input.

- DID document generation enabled based on created wallets, also via password input.
