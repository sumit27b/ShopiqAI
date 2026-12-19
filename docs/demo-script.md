# ShopIQ AI: demo script

What to type, what to click, and what to say, in order. Each step has a **Say** line you can read aloud or
paraphrase, and a **Type** line you can paste or dictate.

Prices shown in the demo come from two sources. Sample catalogue prices are labelled "Sample data". Live prices come
from Google Shopping (Serper) when it is enabled, and each one shows its retrieval time. Say this once, early, so
nobody takes a price as a promise.

---

## Before the demo (5 minutes)

1. Start everything from the project folder:

   ```bash
   ./start.sh
   ```

   Wait for "ShopIQ AI is running." If it stops with a message, read the message. It names the fix.

2. Open **http://localhost:5173** in a browser window, full screen.
3. Check the backend: **http://localhost:8081/actuator/health** should show `"status":"UP"`.
4. Run one search to warm up the app. If the first result takes a few seconds, that is normal.
5. Have this file open on a second screen so you can read the exact lines.

**If something goes wrong**

| Problem | What to say | What to do |
| --- | --- | --- |
| Live results do not load | "Live results are off for this demo, so you are seeing the sample catalogue. Every price is labelled." | Keep going. The sample catalogue has the same features. |
| The assistant answers from guides only | "This is offline mode. It answers from the buying guides and cites them. It does not need an internet connection or a key." | Keep going. Offline mode is a feature, not a fault. |
| The page is blank | "The app is starting up. Give it a moment." | Refresh after 10 seconds. If it is still blank, run `./stop.sh` then `./start.sh`. |

---

## Demo flow (about 10 minutes)

### 1. Opening (30 seconds)

**Say:**
> "ShopIQ AI helps you choose a product within a budget. It does not just list products. It shows you why one fits
> better than another, and it tells you what you give up. Today I'll use headphones, but the same app works for any
> category."

**Point out:** the search form at the top, and the budget field.

---

### 2. Search with a budget (1 minute)

**Type** in the search box:

```
noise cancelling headphones for travel
```

**Budget:** `5000`

**Say:**
> "I'm asking for noise-cancelling headphones for travel, and my budget is five thousand rupees. The app reads the
> request into fields. You can see the reading above the results, so you know what it understood."

**Point out:** the interpreted query line (category, budget, priorities).

**Say:**
> "Each result has a value score out of 100. It is built from four parts: how well the product matches what you asked
> for, 40 points. Review sentiment, 30. Price, 20. How complete the listing data is, 10. The weights are shown on
> screen, so nobody has to trust a hidden formula."

---

### 3. Read a product (1 minute)

**Click** the first product card.

**Say:**
> "Here is the detail page. You see the specifications, every listing we found for this product, and the score
> breakdown. Each listing shows where its price came from and when it was retrieved."

**Point out:** the score breakdown, the listings with their source label, and the review themes.

---

### 4. Compare (1 minute)

**Go back.** Select **two or three** products. Open **Compare**.

**Say:**
> "Now I'll compare the shortlist side by side. Differences are easier to see in a table than in a list of cards."

**Point out:** the **Best price** row and the value score row, then scroll to the specifications to show battery life,
weight, and noise cancelling side by side.

---

### 5. Basket: best product within a budget (1 minute)

**Open** **Basket**. Enter budget `5000`. If the form offers requirement checkboxes, tick **noise cancelling**.

**Say:**
> "The basket picks the single best product that fits my budget. It never goes over budget. It also tells me the
> trade-offs."

**Point out:** the total, the amount left unspent, and the trade-off list.

**Say** (this is the point to make, because the cheapest product is not always the pick):
> "This pick is not the cheapest. The app explains why, and it names the next best option and its price. A shopping
> tool should show you the choice, not just the answer."

---

### 6. Ask the assistant (3 minutes)

Open the **assistant panel**. Start with one of the suggestion chips, then type your own questions.

**Type** or click, one at a time:

1. `Which of these is the best value?`
2. `Spot any hidden trade-offs before I buy`
3. `Explain the value score`
4. `Is it worth stretching my budget?`

**Say** after the first answer:
> "The assistant is answering about the results on this page. It uses the search you just ran, and it cites the
> buying guides it used. The numbers in brackets in the answer match the source chips underneath."

**Point out:** the citation chips under the answer.

**Type** a question the guides answer:

```
Does active noise cancelling drain the battery faster?
```

**Say:**
> "This answer comes from our buying guide on noise cancelling. The guide says ANC uses extra power, so you should
> ask which battery figure a listing quotes, with ANC on or off. It cites that section."

**Type** a question the guides do not cover:

```
Which headphones will be the most popular next year?
```

**Say:**
> "Here the knowledge base does not cover the question, so the assistant says so instead of guessing. This is the
> behaviour I want. A wrong guess costs a buyer money."

---

### 7. Plain-language search with AI (1 minute)

**Type** in the search box, without choosing a category:

```
quiet headphones for flights under 5000
```

**Say:**
> "Now I'll write the request the way I would say it to a friend. The AI reads the request and writes a summary. The
> search itself is the same deterministic search as before. So the AI can explain the results, but it cannot change
> a price or a score."

**Point out:** the summary text and the label that says whether the AI or the built-in rules read the request.

---

### 8. Using the app with AI tools (optional, 1 minute)

**Say:**
> "The same search, product, comparison and basket tools are also available to AI clients over the MCP protocol, at
> the address /mcp. An AI client can then ask the same questions the web app answers, and get the same numbers."

Do not show the MCP setup unless someone asks. It is a backend feature, not part of the visual demo.

---

### 9. Close (30 seconds)

**Say:**
> "To sum up. You set a budget and say what you need. You see a ranked list, and each score is explained. The basket
> stays within budget. The assistant answers from sources it cites, and says so when it does not know. Prices are
> labelled with where they came from and when. The catalogue is sample data, and it is clearly marked."

---

## Questions you may be asked

**Q: Does the AI set the prices or the scores?**
> "No. The model reads the request and writes the summary. Prices, scores and basket totals come from code, and you
> can check them on the detail page."

**Q: Can I buy from this app?**
> "No. It helps you decide. The listing links point to the seller. The app does not take payment."

**Q: Where does the data come from?**
> "The main catalogue is sample data for headphones. It is in plain CSV files, so you can edit it. Live prices come
> from Google Shopping through Serper, when it is enabled. Every price shows its source and time."

**Q: Does it store personal data?**
> "The assistant keeps your chat in memory for the session, and it is not saved to a database. Read the FAQ in the
> knowledge base for the full answer."

**Q: Can it work without an internet connection or a paid AI key?**
> "Yes. With the assistant set to offline mode, it answers from the buying guides and cites them. With a language
> model connected, it can also call the search and comparison tools."

**Q: Which AI model does it use?**
> "It is set up to use Google's Gemini model through Google AI Studio. The app can also use any OpenAI-compatible
> service. Switching is a settings change, not a code change."

**Q: Can I add another product category?**
> "Yes. Each category is defined in one data file, `data/categories.json`. A new category needs no code change."

**Q: How do you stop the AI from guessing?**
> "The assistant only uses the knowledge-base passages it retrieves, and it has a minimum match score. If nothing
> matches well enough, it says the guides do not cover the question."

**Q: What is not finished?**
> "Live prices depend on the Serper source, and it is for local and capstone use. The basket and search do not yet
> say 'no results match that brand' when a brand is not in the catalogue. A search that names an unknown brand
> ignores the brand word."

---

## Words to avoid

| Avoid | Say instead |
| --- | --- |
| "The AI decides the best product" | "The app ranks the products by a score you can see. The AI explains them." |
| "Live prices are guaranteed" | "Live prices show the source and the time they were retrieved." |
| "It buys for you" | "It helps you decide, then you buy from the seller." |
| "It is always right" | "It cites its sources, and it says so when it does not know." |

---

## Voice tips

- Speak the rupee figure as "five thousand rupees", not "5000". Voice input may misread numbers, so check the field after
  dictating.
- Dictate the search text exactly as written above. Voice input is most reliable with short phrases.
- If a voice command adds punctuation or capitals, that does not change the search.
- Pause after each answer for about two seconds. The assistant streams its reply, and the audience reads as it arrives.

---

## After the demo

Run:

```bash
./stop.sh
```

This stops the backend and the frontend. The database container keeps its data. Use `docker compose down -v` only if
you want to delete the data (see [docker-compose.yml](../docker-compose.yml)).
