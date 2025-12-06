# DepChain

**Authors:**  
- Martim Pereira — ist1112272  
- João Pereira — ist1112175  
- Xiting Wang — ist1112191  

**Affiliation:** Instituto Superior Técnico, Av. Rovisco Pais, 1149-001 Lisboa, Portugal  
**Contact:** mail@tecnico.ulisboa.pt  
**Course Page:** [SDTF236 — 2nd Semester](https://fenix.tecnico.ulisboa.pt/disciplinas/SDTF236/2024-2025/2-semestre/)

---

## Abstract

Blockchain technology is a distributed ledger system that eliminates the need for centralized services. While decentralization offers advantages, it also introduces challenges. Uniform agreement is critical for reliability, especially in decentralized finance (DeFi) and cryptocurrency systems, where transactions must withstand failures and malicious behavior without centralized oversight. Our approach addresses arbitrary (Byzantine) failures to ensure system correctness.

**Keywords:** Blockchain · Decentralized architecture · Decentralized finance · Cryptocurrency · Byzantine consensus · Distributed computing

---

## Assumptions

- **Static Membership:** All processes and clients know each other’s addresses from the start.  
- **Public Key Infrastructure:** Every member’s public key is known to all.  
- **Leader/Epoch Change:** No dynamic leader changes; an instance may either decide or abort.  
- **Correct Client Library:** The library is assumed uncompromised.  

---

## Threat Model

### Network
The network may drop, duplicate, reorder, or corrupt messages transiently.  

### Process
Byzantine processes may send corrupted or forged messages, ignore messages, or misbehave as leaders.  

### Client
Clients cannot compromise the library but may control method invocation and arguments.  

---

## Solution

### Network Layers
- **Fair-Loss Link:** Implements basic UDP guarantees using source IP/port validation.  
- **Stubborn Link:** Retransmits messages until acknowledged, using sequence numbers and ACKs.  
- **Perfect Link & Authenticated Perfect Link:** Provide integrity and authentication using public-private key pairs and MACs.  

### Consensus
- **Signed Conditional Collect (SCC) & Byzantine Epoch Consensus:** Ensures that only client-proposed values are decided.  
- Uniform agreement is maintained using Byzantine quorums.  
- Messages include timestamps to prevent tampering.  
- Timer-based aborts (45 seconds) handle network instability or faulty leaders.  

### Client
- Broadcasts signed requests using Perfect Links.  
- Request IDs ensure causal consistency and freshness.  
- Does not require knowledge of the current leader.  

### Server
- **Deterministic Execution:** All nodes execute transactions in the same order.  
- **Causal Consistency:** Ensures requests from a single client are executed sequentially.  
- Batches of transactions are proposed to consensus; out-of-order requests are buffered.  

### Blockchain
- Stores two cryptocurrencies and a blacklist for ISTCoin.  
- Blocks are persisted per node; genesis state is loaded at startup.  
- Supports transfers, balance checks, and batch processing.  

### Smart Contracts
- **blacklist.sol:** Admin-managed list preventing certain users from operations.  
- **ISTCoin.sol:** Implements cryptocurrency with references to the blacklist; supports transfers and allowances.  

---

## Tests

### Byzantine Leader
- Sends arbitrary values; correct nodes detect invalid client signatures.  

### Byzantine Node
- Sends forged or fake values; correctness is maintained via quorum validation.  

### Byzantine Client
- Attempts invalid transactions are rejected by the consensus and blockchain layers.  

---

## Conclusion

The DepChain system is robust against Byzantine failures across network, process, and client layers, maintaining integrity, correctness, and consensus in a decentralized cryptocurrency system.

---

## Project Details

- **Final Grade:** 19.5 / 20
- **Semester:** 2024/2025
