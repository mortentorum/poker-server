# Technical 

1. [x] Rooms are not persisted to database
2. [X] Option to play as guest, just register with a name
3. [X] Rooms list get spammed, takes longer and longer to return (up to 10 seconds before aborted). Client have several
open requests in parallel, spamming itself. Why so slow? Shouldnt all this be in memory and no-blocking?



# UI

1. [x] Option to use four color deck, add to a setting panel, and persist for user
2. [x] Larger cards, make it easy configurable in code so I can test with the UI
3. [x] Possible to use keyboard to avoid mouse. Call/Check (C), Raise (R), Bet (B). After Raise/Bet, type with numbers
and enter to confirm
4. [x] When listing winning hand, include which cards was used. Example when listing TWO PAIRS, also list the
two pairs. Example TWO PAIRS (AA KK)
5. [x] During the game, show this players current best hand. Example during Flop, HIGH-CARD, then turn comes
and user get a pair, switch to PAIR. Etc. Add an user option for this placed same place as four colour deck. (Point 1)
Also consider Hi/Lo games, then list both High and Low (and if no low qualifies, state this)




# Game play
1. [x] Implement Omaha, Omaha 5, Omaha 6
2. [ ] Implement option for dealers choice, dealer can then choose the game each hand before dealing
This will change workflow slightly as its the dealer who need to select a game and press "Next Hand". 
Add a default value that after 30s (configurable when creating game) next hand is started and holdem will be the default game
