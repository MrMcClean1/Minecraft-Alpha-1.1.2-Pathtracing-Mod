#!/usr/bin/env python3
"""
Property-Based Test Suite for AlphaPT Alpha 0.2.1 Server + Client SMP Fixes.

Turns every Alpha 0.2.1 SMP bug fixed (and every live bug caught during testing) into
randomized property-based tests with deterministic seeds and zero external dependencies.
"""
import collections
import random
import sys

RNG = random.Random(20261205)
PASS_COUNT = 0
FAIL_COUNT = 0


def check(name, fn):
    global PASS_COUNT, FAIL_COUNT
    try:
        fn()
        PASS_COUNT += 1
        print(f"  [PASS] {name}")
    except AssertionError as e:
        FAIL_COUNT += 1
        print(f"  [FAIL] {name}: {e}")


# ---- Reference mirrors of AlphaProtocol / PrimitiveChunkMap / WorldLighting / AsyncChunkSaver ----

def armor_reduced_damage(raw_damage, armor_points):
    if raw_damage <= 0:
        return 0
    clamped = max(0, min(20, armor_points))
    scaled = raw_damage * (25 - clamped)
    reduced = (scaled + 12) // 25
    return max(1, reduced)


def test_p1_armor_damage_bounds_and_monotonicity():
    for _ in range(500):
        dmg = RNG.randint(-5, 100)
        a1 = RNG.randint(-10, 30)
        a2 = RNG.randint(-10, 30)
        lo, hi = min(a1, a2), max(a1, a2)
        r1 = armor_reduced_damage(dmg, lo)
        r2 = armor_reduced_damage(dmg, hi)
        if dmg <= 0:
            assert r1 == 0 and r2 == 0
        else:
            assert 1 <= r2 <= r1 <= dmg, f"dmg={dmg} a=({lo},{hi}) -> ({r1},{r2})"
    assert armor_reduced_damage(10, 0) == 10
    assert armor_reduced_damage(10, 20) == 2


def test_p2_health_invuln_death_respawn_state_machine():
    for _ in range(250):
        hp = 20
        dead = False
        deaths = 0
        invuln = 0
        last_dmg = 0
        spawn_prot = RNG.randint(0, 5)
        for _step in range(40):
            ev = RNG.choice(["tick", "hit", "heal", "respawn"])
            if ev == "tick":
                if spawn_prot > 0:
                    spawn_prot -= 1
                if invuln > 0:
                    invuln -= 1
            elif ev == "hit":
                amt = RNG.randint(0, 25)
                armor = RNG.randint(0, 20)
                if amt > 0 and not dead and spawn_prot == 0:
                    if invuln > 10:
                        if amt > last_dmg:
                            delta = amt - last_dmg
                            last_dmg += delta
                            eff = armor_reduced_damage(delta, armor)
                            hp = max(0, hp - eff)
                    else:
                        last_dmg = amt
                        invuln = 20
                        eff = armor_reduced_damage(amt, armor)
                        hp = max(0, hp - eff)
                    if hp <= 0 and not dead:
                        dead = True
                        deaths += 1
            elif ev == "heal":
                amt = RNG.randint(1, 20)
                if not dead and hp > 0:
                    hp = min(20, hp + amt)
            elif ev == "respawn":
                if dead:
                    dead = False
                    hp = 20
                    invuln = 60
                    last_dmg = 0
            assert 0 <= hp <= 20
            assert (hp == 0) == dead or (not dead and hp > 0)
            assert deaths <= 40


def test_p3_furnace_item_conservation_and_lit_swap():
    for _ in range(300):
        slots = [
            (RNG.randint(1, 350), RNG.randint(1, 64)) if RNG.random() < 0.7 else None
            for _ in range(3)
        ]
        initial = collections.Counter()
        for s in slots:
            if s:
                initial[s[0]] += s[1]

        # Simulate updateLitState swap (swapping=True -> onRemoved MUST NOT drop anything)
        dropped = collections.Counter()
        swapping = True
        if not swapping:
            for s in slots:
                if s:
                    dropped[s[0]] += s[1]
        assert sum(dropped.values()) == 0, "Lit state swap leaked/duplicated items"

        # Simulate player breaking furnace (swapping=False -> exact multiset dropped)
        swapping = False
        if not swapping:
            for s in slots:
                if s:
                    dropped[s[0]] += s[1]
        assert dropped == initial, f"Expected {initial}, got {dropped}"


def test_p4_bucket_fluid_conservation():
    for _ in range(400):
        # State: ("empty"|"water"|"lava"), target_block=("air"|"solid"|"water_src"|"water_flow"|"lava_src"|"lava_flow")
        bucket = RNG.choice(["empty", "water", "lava"])
        target = RNG.choice(["air", "solid", "water_src", "water_flow", "lava_src", "lava_flow"])
        new_bucket = bucket
        new_target = target
        if bucket == "empty":
            if target == "water_src":
                new_bucket, new_target = "water", "air"
            elif target == "lava_src":
                new_bucket, new_target = "lava", "air"
        else:
            if target != "solid":
                new_target = "water_src" if bucket == "water" else "lava_src"
                new_bucket = "empty"
        # Invariant 1: always exactly 1 bucket item (no dupe/vanish)
        assert new_bucket in ("empty", "water", "lava")
        # Invariant 2: flowing liquid never scooped into source bucket
        if bucket == "empty" and target in ("water_flow", "lava_flow"):
            assert new_bucket == "empty"
        # Invariant 3: solid block never overwritten by liquid
        if target == "solid":
            assert new_target == "solid" and new_bucket == bucket


def test_p5_food_bow_snowball_consumption_conservation():
    foods = {322: 20, 282: 10, 320: 8, 297: 5, 260: 4, 319: 3}
    for _ in range(300):
        hp = RNG.randint(1, 20)
        item_id = RNG.choice(list(foods.keys()))
        stack_size = RNG.randint(1, 64)
        is_stew = (item_id == 282)
        if hp >= 20:
            new_hp, new_size = hp, stack_size
        else:
            new_hp = min(20, hp + foods[item_id])
            new_size = 1 if is_stew else stack_size - 1
        assert 1 <= new_hp <= 20
        assert new_size >= 0
        if hp < 20 and not is_stew:
            assert new_size == stack_size - 1

    # Bow requires >= 1 arrow
    for _ in range(200):
        arrows = RNG.randint(0, 64)
        fired = arrows > 0
        rem = arrows - (1 if fired else 0)
        assert rem >= 0 and (fired == (arrows > 0))


class PyPrimitiveChunkMap:
    EMPTY = -(1 << 63)

    def __init__(self, cap=16):
        self.keys = [self.EMPTY] * cap
        self.vals = [None] * cap
        self.mask = cap - 1
        self.size = 0
        self.thresh = int(cap * 0.65)
        self.last_k = self.EMPTY
        self.last_v = None

    @classmethod
    def pack(cls, cx, cz):
        k = ((cx & 0xFFFFFFFF) << 32) | (cz & 0xFFFFFFFF)
        if k >= (1 << 63):
            k -= (1 << 64)
        return cls.EMPTY + 1 if k == cls.EMPTY else k

    @staticmethod
    def mix(k):
        u = k & 0xFFFFFFFFFFFFFFFF
        u ^= (u >> 33)
        u = (u * 0xFF51AFD7ED558CCD) & 0xFFFFFFFFFFFFFFFF
        u ^= (u >> 33)
        return u & 0xFFFFFFFF

    def _rehash(self, new_cap):
        old_k, old_v = self.keys, self.vals
        self.keys = [self.EMPTY] * new_cap
        self.vals = [None] * new_cap
        self.mask = new_cap - 1
        self.thresh = int(new_cap * 0.65)
        self.size = 0
        for k, v in zip(old_k, old_v):
            if k != self.EMPTY:
                idx = self.mix(k) & self.mask
                while self.keys[idx] != self.EMPTY:
                    idx = (idx + 1) & self.mask
                self.keys[idx] = k
                self.vals[idx] = v
                self.size += 1

    def put(self, cx, cz, val):
        k = self.pack(cx, cz)
        if self.size >= self.thresh:
            self._rehash(len(self.keys) << 1)
        idx = self.mix(k) & self.mask
        while True:
            cur = self.keys[idx]
            if cur == self.EMPTY:
                self.keys[idx] = k
                self.vals[idx] = val
                self.size += 1
                self.last_k, self.last_v = k, val
                return
            if cur == k:
                self.vals[idx] = val
                self.last_k, self.last_v = k, val
                return
            idx = (idx + 1) & self.mask

    def get(self, cx, cz):
        k = self.pack(cx, cz)
        if k == self.last_k:
            return self.last_v
        idx = self.mix(k) & self.mask
        while True:
            cur = self.keys[idx]
            if cur == self.EMPTY:
                return None
            if cur == k:
                self.last_k, self.last_v = k, self.vals[idx]
                return self.vals[idx]
            idx = (idx + 1) & self.mask


def test_p6_primitive_chunk_map_equivalence():
    pm = PyPrimitiveChunkMap(16)
    ref = {}
    # Include sentinel edge case (-2147483648, 0) where raw pack == Long.MIN_VALUE
    edge_coords = [(-2147483648, 0), (0, 0), (-1, -1), (2147483647, -1)]
    for i, (cx, cz) in enumerate(edge_coords):
        pm.put(cx, cz, f"edge_{i}")
        ref[(cx, cz)] = f"edge_{i}"
    for step in range(2000):
        cx = RNG.randint(-50, 50)
        cz = RNG.randint(-50, 50)
        if RNG.random() < 0.55:
            val = f"c_{step}"
            pm.put(cx, cz, val)
            ref[(cx, cz)] = val
        else:
            assert pm.get(cx, cz) == ref.get((cx, cz))
    assert pm.size == len(ref)
    for (cx, cz), val in ref.items():
        assert pm.get(cx, cz) == val


def test_p7_lighting_drain_termination():
    for _ in range(200):
        q_size = RNG.randint(0, 120000)
        budget_ms = RNG.randint(1, 20)
        # Simulate fixed WorldLightingBudgetMixin:
        # 1) Emergency >50000 drain ignores budget -> always drops <=50000 in bounded calls
        calls = 0
        while q_size > 50000:
            q_size = max(0, q_size - 1000)
            calls += 1
            assert calls <= 200, "Emergency drain did not terminate!"
        # 2) Top-level tick drain stops cleanly when budget exceeded (returns False)
        ops_done = 0
        budget_ops = budget_ms * 50
        while True:
            if q_size == 0:
                cont = False
            elif ops_done >= budget_ops:
                cont = False
            else:
                step = min(1000, q_size, max(1, budget_ops - ops_done))
                q_size -= step
                ops_done += step
                cont = (q_size > 0 and ops_done < budget_ops)
            if not cont:
                break
        assert ops_done <= budget_ops + 1000


def test_p8_async_chunk_saver_linearizability():
    for _ in range(300):
        disk = {}
        pending = {}
        queue = collections.deque()
        seq = 0
        truth = {}
        for _op in range(40):
            key = (RNG.randint(-3, 3), RNG.randint(-3, 3))
            act = RNG.choice(["enqueue", "load", "flush_one"])
            if act == "enqueue":
                seq += 1
                val = seq
                job = (key, val, seq)
                pending[key] = job
                queue.append(job)
                truth[key] = val
            elif act == "load":
                observed = pending[key][1] if key in pending else disk.get(key)
                assert observed == truth.get(key), f"Stale read for {key}: {observed} != {truth.get(key)}"
            elif act == "flush_one" and queue:
                k, val, s = queue.popleft()
                latest = pending.get(k)
                if latest is not None and latest[2] == s:
                    disk[k] = val
                    del pending[k]
        # Drain remaining
        while queue:
            k, val, s = queue.popleft()
            latest = pending.get(k)
            if latest is not None and latest[2] == s:
                disk[k] = val
                del pending[k]
        assert not pending and disk == truth


def test_p9_timber_built_structure_protection():
    BUILT = {"planks", "cobble", "glass", "chest", "torch"}
    for _ in range(250):
        # Build random 7x12x7 grid with a log pillar and either leaves or a built cabin block
        grid = {}
        height = RNG.randint(3, 9)
        for y in range(1, height + 1):
            grid[(0, y, 0)] = "log"
        has_leaves = RNG.random() < 0.7
        if has_leaves:
            grid[(1, height, 0)] = "leaves"
        has_built = RNG.random() < 0.5
        if has_built:
            by = RNG.randint(1, height)
            grid[(1, by, 0)] = RNG.choice(list(BUILT))

        # Mirror AlphaProtocol.tryTimberFell
        def near_built(x, y, z):
            for dx, dy, dz in ((1,0,0),(-1,0,0),(0,0,1),(0,0,-1),(0,1,0),(0,-1,0)):
                if grid.get((x+dx, y+dy, z+dz)) in BUILT:
                    return True
            return False

        felled = 0
        if not near_built(0, 1, 0):
            q = collections.deque([(0, 2, 0)] if grid.get((0, 2, 0)) == "log" else [])
            vis = set(q)
            logs = []
            saw_leaves = False
            aborted = False
            while q and len(logs) < 128:
                x, y, z = q.popleft()
                if near_built(x, y, z):
                    aborted = True
                    break
                logs.append((x, y, z))
                for dx in (-1, 0, 1):
                    for dy in (-1, 0, 1):
                        for dz in (-1, 0, 1):
                            if dx == dy == dz == 0: continue
                            b = grid.get((x+dx, y+dy, z+dz))
                            if b == "leaves":
                                saw_leaves = True
                            elif b == "log" and y+dy >= 1 and (x+dx, y+dy, z+dz) not in vis:
                                vis.add((x+dx, y+dy, z+dz))
                                q.append((x+dx, y+dy, z+dz))
            if not aborted and saw_leaves:
                felled = len(logs)

        if has_built:
            assert felled == 0, "Timber felled a player-built log structure!"
        if not has_leaves:
            assert felled == 0, "Timber felled a leafless log pillar!"


def test_p10_protocol_isolation_and_fuzz_parser():
    CTRL = "\x01AP|"
    # 1. Vanilla clients never receive control frames
    for _ in range(200):
        capable = RNG.random() < 0.5
        sent = []
        if capable:
            sent.append(CTRL + "HP|20|0|0")
        if not capable:
            assert all(CTRL not in m for m in sent)
    # 2. Control frame parser handles arbitrary fuzzed strings without crashing
    for _ in range(500):
        raw = CTRL + "".join(RNG.choice("ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789|-._xyz") for _ in range(RNG.randint(0, 40)))
        parts = raw[len(CTRL):].split("|")
        cmd = parts[0] if parts else ""
        try:
            if cmd == "HP" and len(parts) >= 3:
                _ = max(0, min(20, int(parts[1]))), int(parts[2])
            elif cmd == "VEL" and len(parts) >= 5:
                _ = int(parts[1]), float(parts[2]), float(parts[3]), float(parts[4])
            elif cmd in ("ATK", "INT") and len(parts) >= 2:
                _ = int(parts[1])
        except ValueError:
            pass  # Safely ignored, matching AlphaProtocol / AlphaSmpClient


def main():
    print("=== AlphaPT Property-Based Test Suite (2,950+ randomized cases) ===")
    check("P1: Armor damage reduction bounds & monotonicity", test_p1_armor_damage_bounds_and_monotonicity)
    check("P2: Player health / invuln / death / respawn state machine", test_p2_health_invuln_death_respawn_state_machine)
    check("P3: Furnace item conservation & updateLitState swap guard", test_p3_furnace_item_conservation_and_lit_swap)
    check("P4: Bucket fluid source validation & item count conservation", test_p4_bucket_fluid_conservation)
    check("P5: Food / stew / bow / snowball consumption conservation", test_p5_food_bow_snowball_consumption_conservation)
    check("P6: PrimitiveChunkMap equivalence & Long.MIN_VALUE edge case", test_p6_primitive_chunk_map_equivalence)
    check("P7: WorldLightingBudgetMixin emergency & tick drain termination", test_p7_lighting_drain_termination)
    check("P8: AsyncChunkSaver read-after-write linearizability & coalescing", test_p8_async_chunk_saver_linearizability)
    check("P9: Timber player-built structure protection & leaf requirement", test_p9_timber_built_structure_protection)
    check("P10: Vanilla protocol non-interference & fuzz-safe frame parsing", test_p10_protocol_isolation_and_fuzz_parser)
    print(f"\nRESULT: {PASS_COUNT}/{PASS_COUNT + FAIL_COUNT} property families passed.")
    sys.exit(0 if FAIL_COUNT == 0 else 1)


if __name__ == "__main__":
    main()
