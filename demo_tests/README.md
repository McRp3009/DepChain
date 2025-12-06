# Work done by:
- Group 4
    - Martim Pereira ist1112272
    - João Pereira ist1112175
    - Xiting Wang ist1112191

# Building the project
To create the jars needed all that is needed is to run the build.bat (/.sh) found in the root directory. It creates the necessary .jar files that will be used in the scripts to run the demo and tests.

# Demo and Tests for DepChain project
For this project we have our client.jar and node.jar that start a client and node instance respectively. Leveraging this we created two scripts responsible for running these jars. These are found in the /demo_tests/client and /demo_tests/node directories.

For this demo and tests there are available three client accounts:
 - Alice
    - initial DeoCoin balance = 5000
    - initial ISTCoin balance = 100000000
 - Bob
    - initial DEPCOIN balance = 5000
    - initial ISTCoin balance = 0
 - Charlie
    - initial DEPCOIN balance = 0
    - initial ISTCoin balance = 0

## Key files
The key files are already included inside the directory /demo_tests/blockhain_keys and the script that generates them is named keys.bat(/.sh)

## Config Files
Both for the demo and test portion of the project they are based on config files that include the information regarding the node's and these correspond to our static configuration of the system. There are a total of seven files, one corresponding to the demo and the remaining to the several tests that will be explained below.

## Running the scripts
The scripts necessary to run the 4 node instances and client are found in demo_tests/node/node_demo_tests.bat(/.sh) and demo_tests/client/client_demo.bat(/.sh) and are run as follows:

### node_demo_tests
```sh
node_demo_tests.bat(./sh) <config-file>
```
- config-file - file to be used as static config

### client_demo
```sh
client_demo.bat(./sh) <config-file> <port> <account_name> <behavior>
```
- config-file - file to be used as static config
- port - port the client will use to connect to nodes
- account_name - name of the account to connect: there are three available client accounts - Alice, Bob and Charlie
- behavior - flag for the behavior for the client to have

Notes:
- For each test and demo the config file passed should be the same for both nodes and client.
- Please use node 5100, 5200 and 5300 for the client port since we have a unique logic for the ports in our app. This does not mean that another port cannot be used, but it might risk to break the entire system.
- After running the node script wait a bit for the setup. If you try to run the client very quickly it might happen that the nodes haven't finished setting up.

### Byzantine Node Tests (Stage 1)

#### Demo (config1.json)
This config file is used to run the demo where no nodes have byzantine behaviors.
After having run the node and client scripts, the terminal on the client side can be used to perform the various operations below (which are also printed in the terminal):

```
Menu:
DEPCOIN OPERATIONS :
    - DEPCOIN send <amount> <receiver>
    - DEPCOIN balance
ISTCOIN OPERATIONS :
    - ISTCOIN transfer <amount> <receiver>
    - ISTCOIN transferFrom <amount> <sender> <receiver>
    - ISTCOIN balance <target>
    - ISTCOIN approve <amount> <target>
    - ISTCOIN allowence <owner> <spender>
BLACKLIST OPERATIONS :
    - BLACKLIST add <name>
    - BLACKLIST remove <name>
    - BLACKLIST isBlacklisted <name>
OTHER:
    - EXIT
```

You should see after some time the response messages from the nodes saying they all decided on the value imputed

#### Test 1 (config2.json)
This config file is used to run the test where the leader node tries to send different collections of states to nodes. In this case it will forge it's own state and send it in the collected states to node 1 and send the correct state to the other's.

Once again run the scripts with the config2.json and you should see that despite this "fake state" all nodes where still able to decide on the same value.

#### Test 2 (config3.json)
This config file is used to run the test where node 1 tries to send a state with a "fake value". In this case it will forge it's own state and send it to the leader node after having received the READ message from it.

Once again run the scripts with the config3.json and you should see that despite this "fake state" all nodes where still able to decide on the same value.

#### Test 3 (config4.json)
This config file is used to run the test where node 1 tries to forge a write, meaning that it will broadcast a WRITE message with a fake value that does not come from the collected states.

Once again run the scripts with the config4.json and you should see that despite this "fake write" all nodes where still able to decide on the same value.

#### Test 4 (config5.json)
This config file is used to run the test where node 1 tries to forge a accept, meaning that it will broadcast a ACCEPT message with a fake value that does not come from reaching a byzantine quorum of writes.

Once again run the scripts with the config4.json and you should see that despite this "fake accept" all nodes where still able to decide on the same value.

#### Test 5 (config6.json)
This config file is used to run the test where node 1 just stops responding to messages coming from other nodes.

Once again run the scripts with the config6.json and see that this leads to all other nodes deciding on the inputed value while node 1 aborts to to the timeout mechanic.


### Byzanine Client Tests (Stage 2)

To start these tests first off do:
- connect node_demo_tests.bat (/.sh) using config1.json

Note: all the tests below will be performed using config1.json also

#### Client Transfer Negative Amount
- a client can attempt to transfer negative amounts to interfere with the normal behavior of both DepCoin and ISTCoin accounts. To perform this test you do:
    - connect client_demo.bat (/.sh) using port **5100**, **Alice** as the account name and **NORMAL** behavior
    - in the client terminal type the following command: **DEPCOIN send -100 Bob**
        - the result will be
            - ***"[!] Invalid Operation: <amount> must be a positive integer"***
    - in the client terminal type the following command: **ISTCOIN transfer -100 Bob**
        - the result will be
            - ***" - [ERROR] - Amount must be greater than 0"***

#### Client Transfer Money to Himself
- a client can attempt to transfer currency to himself (despite not being usefull). To perform this test you do:
    - connect client_demo.bat (/.sh) using port **5100**, **Alice** as the account name and **NORMAL** behavior
    - in the client terminal type the following command: **DEPCOIN send 500 Alice**
        - the result will be
            - ***" - Transaction successful!"***
- the output is as expected since Alice is still able to send money to herself despite not having any advantages in our application.

#### Client Fakes Signature
- a client can attempt to transfer currency to himself (despite not being usefull). To perform this test you do:
    - connect client_demo.bat (/.sh) using port **5100**, **Alice** as the account name and **FAKE_SIGNATURE** behavior
    - in the client terminal type the following command: **DEPCOIN send 500 Bob**
        - the result will actually never arrive since the nodes are logic makes them simply ignore messages with wrong signatures from clients

#### Client TransferFrom without having allowence
- a client can attempt to transferFrom an account (sender account) to another (receiver account), but it will only work if the owner of the sender account has allowed for transfer from the his account by the connected client, and also in an amount apporved by him
    - connect client_demo.bat (/.sh) using port **5200**, **Bob** as the account name and **NORMAL** behavior
    - in the client terminal type the following command: **DEPCOIN transferFrom 100 Alice Bob**: this means that Bob is attempting to transfer 100 ISTCoin from Alice's account into his account
        - the result will be
            - ***" - Transfer failed: - Insufficient Allowance to perform this transfer"***
- the output is as expected since Alice never approved for any kind of transfer from her account coming from Bob

#### Try to blacklist without being an admin
- a client can attempt to blacklist another account, but won't be able to do it unless he has permissions. In our application and smart contract logic only the owner of the contract has permissions, thus being the sole administrator
    - connect client_demo.bat (/.sh) using port **5200**, **Bob** as the account name and **NORMAL** behavior
    - in the client terminal type the following command: **BLACKLIST add Alice**
        - the result will be
            - ***" - Add to blacklist failed: - Not authorized"***

#### Client Transfer Amount he doesnt have
- a client can attempt to transfer amounts he doens't have but it will fail. To perform this test you do:
    - connect client_demo.bat (/.sh) using port **5100**, **Alice** as the account name and **NORMAL** behavior
    - in the client terminal type the following command: **DEPCOIN send 5001 Bob**
        - the result will be
            - ***" - Transaction Failed: - [Reason] - Insufficient balance"***
    - in the client terminal type the following command: **ISTCOIN transfer -100 Bob**
        - the result will be
            - ***" - Transfer failed: - Insufficient Balance to perform this transfer"***