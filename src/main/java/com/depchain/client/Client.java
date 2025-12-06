package com.depchain.client;

import org.json.JSONObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Scanner;

public class Client {

    private static ClientLibrary clientLibrary;

    private static final String HELP_MESSAGE =
            """
            Menu:
            DEPCOIN OPERATIONS :
             - DEPCOIN send <amount> <receiver>
             - DEPCOIN balance
            ISTCOIN OPERATIONS :
             - ISTCOIN transfer <amount> <receiver>
             - ISTCOIN transferFrom <amount> <sender> <receiver>
             - ISTCOIN balance <target>
             - ISTCOIN approve <amount> <target>
             - ISTCOIN allowance <owner> <spender>
            BLACKLIST OPERATIONS :
             - BLACKLIST add <name>
             - BLACKLIST remove <name>
             - BLACKLIST isBlacklisted <name>
            OTHER:
             - EXIT
            """;

    public static void main(String[] args) {
        if (args.length != 4) {
            System.err.println("Usage: java Client <path to config1.json> <port> <client_name> <behavior>");
            System.exit(1);
        }

        System.out.println("[+] Starting Client...");
        
        String configPath = args[0];
        int port = Integer.parseInt(args[1]);
        String name = args[2];
        String behaviour = args[3];
        if(behaviour.equals("NORMAL") || behaviour.equals("FAKE_SIGNATURE")) {
        } else {
            System.out.println("[!] Invalid Behaviour: " + behaviour + ". Defaulting to NORMAL.");
            behaviour = "NORMAL";
        }

        String content = null;
        try {
            content = new String(Files.readAllBytes(Paths.get(configPath)));
        } catch (IOException e) {
            e.printStackTrace();
            throw new RuntimeException(e);
        }
        JSONObject config = new JSONObject(content);
        try {
            clientLibrary = new ClientLibrary(config, port, name, behaviour);
            initUserInteraction();
        } catch (Exception e) {
            System.out.println(e.getMessage());
            System.exit(1);
        }
    }

    private static void initUserInteraction() throws InterruptedException {

        System.out.println(HELP_MESSAGE);

        Scanner scanner = new Scanner(System.in);
        System.out.print("Group4@DepChain~$ ");
        while (true) {
            String input = scanner.nextLine();

            String[] parts = input.split(" ");
            String command = parts[0];

            switch (command) {
                case "DEPCOIN" -> {
                    handleDepCoinTransaction(parts);
                }              
                
                case "ISTCOIN" -> {
                    handleISTCoinTransaction(parts);                    
                }

                case "BLACKLIST" -> {
                    handleBlacklistTransaction(parts);                    
                }
                case "EXIT" -> {
                    clientLibrary.exit();
                    scanner.close();
                    return;
                }
                default -> System.out.println("[?] Invalid command");
            }
            System.out.print("Group4@DepChain~$ ");

        }

    }

    private static void handleBlacklistTransaction(String[] parts) {
        String operation = parts[1];
        switch (operation) {
            case "add" -> {
                if (parts.length != 3) {
                    System.out.println("[?] Usage: BLACKLIST add <name>");
                    return; 
                }

                String address = parts[2];

                // Launch a new thread to perform the operation
                new Thread(() -> {
                    try {
                        clientLibrary.addToBlacklist(address);
                    } catch (Exception e) {
                        System.out.println(e.getMessage());
                    }
                }).start();

            }
            case "remove" -> {
                if (parts.length != 3) {
                    System.out.println("[?] Usage: BLACKLIST remove <address>");
                    return;
                }

                String address = parts[2];

                // Launch a new thread to perform the operation
                new Thread(() -> {
                    try {
                        clientLibrary.removeFromBlacklist(address);
                    } catch (Exception e) {
                        System.out.println(e.getMessage());
                    }
                }).start();
                                
            }
            case "isBlacklisted" -> {
                if (parts.length != 3) {
                    System.out.println("[?] Usage: BLACKLIST isBlacklisted <address>");
                    return;
                }

                String address = parts[2];

                // Launch a new thread to perform the operation
                new Thread(() -> {
                    try {
                        clientLibrary.isBlacklisted(address);
                    } catch (Exception e) {
                        System.out.println(e.getMessage());
                    }
                }).start();
                                
            }
            default -> System.out.println("[?] Invalid command");
        }
    }

    private static void handleISTCoinTransaction(String[] parts) {
        String operation = parts[1];
        switch (operation) {
            case "transfer" -> {
                if (parts.length != 4) {
                    System.out.println("[?] Usage: ISTCOIN transfer <amount> <name>");
                    return; 
                }

                // check to see if parts[2] is a int
                long amount;
                try {
                    amount = Long.parseLong(parts[2]);
                } catch (NumberFormatException e) {
                    System.out.println("[!] Invalid Operation: <amount> must be an integer");
                    return;
                }

                String address = parts[3];

                // Launch a new thread to perform the operation
                new Thread(() -> {
                    try {
                        clientLibrary.transferISTCoin(amount, address);
                    } catch (Exception e) {
                        System.out.println(e.getMessage());
                    }
                }).start();

            }
            case "balance" -> {
                if (parts.length != 3) {
                    System.out.println("[?] Usage: ISTCOIN balance <target>");
                    return;
                }

                String target = parts[2];

                // Launch a new thread to perform the operation
                new Thread(() -> {
                    try {
                        clientLibrary.getISTCoinBalance(target);
                    } catch (Exception e) {
                        System.out.println(e.getMessage());
                    }
                }).start();
                                
            }
            case "approve" -> {
                if (parts.length != 4) {
                    System.out.println("[?] Usage: ISTCOIN approve <amount> <name>");
                    return; 
                }

                new Thread(() -> {
                    // check to see if parts[2] is a int
                    long amount;
                    try {
                        amount = Long.parseLong(parts[2]);
                    } catch (NumberFormatException e) {
                        System.out.println("[!] Invalid Operation: <amount> must be an integer");
                        return;
                    }

                    if(amount < 0) {
                        System.out.println("[!] Invalid Operation: <amount> must be a positive integer");
                        return;
                    }

                    String address = parts[3];

                    // Launch a new thread to perform the operation
                    try {
                        clientLibrary.approveISTCoin(amount, address);
                    } catch (Exception e) {
                        System.out.println(e.getMessage());
                    }
                }).start();

            }
            case "allowance" -> {
                if (parts.length != 4) {
                    System.out.println("[?] Usage: ISTCOIN allowance <owner> <spender>");
                    return;
                }

                String owner = parts[2];
                String spender = parts[3];

                // Launch a new thread to perform the operation
                new Thread(() -> {
                    try {
                        clientLibrary.getISTCoinAllowance(owner, spender);
                    } catch (Exception e) {
                        System.out.println(e.getMessage());
                    }
                }).start();
            }
            case "transferFrom" -> {
                if (parts.length != 5) {
                    System.out.println("[?] Usage: ISTCOIN transferFrom <amount> <sender> <receiver>");
                    return; 
                }

                // check to see if parts[2] is a int
                long amount;
                try {
                    amount = Long.parseLong(parts[2]);
                } catch (NumberFormatException e) {
                    System.out.println("[!] Invalid Operation: <amount> must be an integer");
                    return;
                }

                String sender = parts[3];
                String receiver = parts[4];

                // Launch a new thread to perform the operation
                new Thread(() -> {
                    try {
                        clientLibrary.transferFromISTCoin(amount, sender, receiver);
                    } catch (Exception e) {
                        System.out.println(e.getMessage());
                    }
                }).start();

            }
            default -> System.out.println("[?] Invalid command");
        }
    }

    private static void handleDepCoinTransaction(String[] parts) {
        String operation = parts[1];

        switch (operation) {
            case "send" -> {
                if (parts.length != 4) {
                    System.out.println("[?] Usage: DEPCOIN send <amount> <address>");
                    return; 
                }

                // check to see if parts[2] is a int
                long amount;
                try {
                    amount = Long.parseLong(parts[2]);

                    if(amount < 0) {
                        System.out.println("[!] Invalid Operation: <amount> must be a positive integer");
                        return;
                    }

                } catch (NumberFormatException e) {
                    System.out.println("[!] Invalid Operation: <amount> must be an integer");
                    return;
                }

                String address = parts[3];

                // Launch a new thread to perform the operation
                new Thread(() -> {
                    try {
                        clientLibrary.sendDepCoin(amount, address);
                    } catch (Exception e) {
                        System.out.println(e.getMessage());
                    }
                }).start();

            }
            case "balance" -> {
                if (parts.length != 2) {
                    System.out.println("[?] Usage: DEPCOIN balance");
                    return;
                }

                // Launch a new thread to perform the operation
                new Thread(() -> {
                    try {
                        clientLibrary.getDepCoinBalance();
                    } catch (Exception e) {
                        System.out.println(e.getMessage());
                    }
                }).start();
                                
            }
            default -> System.out.println("[?] Invalid command");
        }
    }

}
