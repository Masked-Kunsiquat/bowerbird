"""Invented training questions, written without looking at the set-aside half of tools/nano/hangr-chat.

{i} is one piece, {d} a past day, {p} a period, {k} a kind of clothes.
"""
ITEMS="grey blazer|denim jacket|white sneakers|red scarf|linen shirt|black boots|green cardigan|striped tee|wool coat|navy chinos|floral dress|leather belt|yellow raincoat|brown loafers|silk blouse".split("|")
DAYS="on Monday|last Tuesday|yesterday|on June 3|two days ago|on the 14th|last Saturday|on March 9th|the day before yesterday|on 2026-05-02|this past Thursday|on my birthday, May 6|today".split("|")
PERS="lately|in a month|for 3 weeks|recently|in the last 30 days|for ages|in a while|this past month|in 10 days".split("|")
KINDS="jackets|shoes|black tops|dresses|jeans|summer clothes|blue shirts|sweaters|Northline pieces|hats".split("|")
T={
"wear_count":["how many times have I worn my {i}","how often did i wear the {i}","number of wears on the {i}?","wear count {i}","how many wears does my {i} have","times worn: {i}","has my {i} been worn a lot? how many times","tell me how many times the {i} has been out","count of wears for my {i}","how much have I worn the {i} so far, as a number"],
"not_worn_since":["what haven't I worn {p}","clothes I haven't touched {p}","show me what I have not worn {p}","which pieces have been sitting unused {p}","what have i been ignoring {p}","anything I didn't wear {p}?","which of my things have I neglected {p}","stuff not worn {p}","list what's gone unworn {p}","what did I forget about in my closet {p}"],
"worn_on":["what did I wear {d}","what was i wearing {d}","my outfit {d}?","show me the outfit from {d}","what did I have on {d}","which clothes did I put on {d}","remind me what I wore {d}","what outfit did I log {d}","can you find what I wore {d}","{d}, what was my outfit"],
"never_worn":["what have I never worn","which clothes have I never put on","things I own but never wore","show items with zero wears","anything still with the tags on, never worn?","never worn clothes","pieces I haven't worn even once","what did I buy and never wear","list everything that has never been worn","which items have not been worn a single time","clothes with no wears at all","is there anything I've never once worn"],
"needs_wash":["what's dirty","what do I need to wash","which clothes need laundry","show me the dirty clothes","what is in the hamper right now","laundry list please","anything waiting for the wash?","what should go in the washing machine","which of my things aren't clean","clothes to wash","do I have dirty clothes, which ones","what's in my laundry pile"],
"last_outfit":["what did I wear last","my last outfit","what was the most recent outfit I wore","show my latest look","what did i have on last time","previous outfit","the last thing I wore","most recent log","what was I last wearing","pull up my latest outfit","last logged outfit please","which outfit did I wear most recently"],
"item_count":["how many clothes do I own","how many items are in my wardrobe","total number of pieces","how big is my closet","wardrobe count","how many things do I have in total","count all my clothes","number of items in my closet","how many garments in all","what's the total of everything I own","how many pieces are in here altogether","size of my wardrobe in items"],
"most_worn":["what do I wear the most","my most worn piece","which item gets the most use","what's my most used item of clothing","favorite by number of wears","which piece have I worn more than anything","top worn item","the thing I wear most often","what do I always end up wearing","which of my clothes has the highest wear count","what's worn most in my closet","number one most worn item"],
"none":["how many {k} do I have","do I own any {k}","show me my {k}","what goes with my {i}","is my {i} clean","when did I last wear my {i}","did I wear my {i} {d}","what should I wear tomorrow","what should I wear to a wedding","how do I wash my {i}","what's my least worn item","what did I wear last week","which {k} do I wear most","what did I wear in March","should I sell my {i}","how much did my {i} cost","what is my most expensive piece","pick an outfit for rain","what colors do I wear the most","how many {k} have I never worn","can I wear {k} in winter","hello","thanks, that helps","what did I wear with my {i} last time","how many times should I wear {k} before washing","what brand is my {i}","pack for a 3 day trip","is my {i} warm enough for today","which {k} haven't I worn lately","how many outfits did I log this month","what's my wardrobe worth","what is the oldest thing I own","which brand do I have most of","how do I store my {i}","have I worn my {i} this month","add my {i} to the laundry","delete my {i}","what am I missing in my wardrobe","give me an outfit with my {i}","does my {i} match {k}"]}


def extra(rnd, each=60):
    """(question, kind) pairs: up to `each` per kind, four times as many for "none"."""
    out = []
    for kind, templates in T.items():
        seen, tries = set(), 0
        while len(seen) < each * (4 if kind == "none" else 1) and tries < 5000:
            tries += 1
            text = rnd.choice(templates).format(i=rnd.choice(ITEMS), d=rnd.choice(DAYS), p=rnd.choice(PERS), k=rnd.choice(KINDS))
            if rnd.random() < .4: text = text.lower()
            if rnd.random() < .4: text = text.rstrip("?") + "?"
            if rnd.random() < .1: text = rnd.choice(["hey, ", "please ", "can you tell me ", "ok so "]) + text
            seen.add(text)
        out += [(text, kind) for text in sorted(seen)]
    return out
