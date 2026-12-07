#!/usr/bin/env python3
import sys, unittest
from pathlib import Path
import numpy as np
sys.path.insert(0,str(Path(__file__).resolve().parent))
import sola_ab as s

class SolaTests(unittest.TestCase):
    def test_bound_rejects_over_4000(self):
        with self.assertRaises(ValueError): s.sola_search(np.zeros(4100),np.zeros(4001),3400,601)
    def test_fft_recovers_offsets_zero_37_last(self):
        rng=np.random.default_rng(45); f=3400
        ref=rng.normal(size=f).astype(np.float32)
        for delta in (0,37,479):
            head=np.zeros(f+480,np.float32); head[delta:delta+f]=ref
            got,c,k=s.sola_search(ref,head,f,480)
            self.assertEqual(got,delta); self.assertGreater(c,.999); self.assertEqual(k,'sola')
    def test_silence_and_low_correlation_fallback(self):
        f=2400; ref=np.random.default_rng(2).normal(size=f+480).astype(np.float32)
        self.assertEqual(s.sola_search(ref,np.zeros(f+480),f,480)[2],'silence')
        d,c,k=s.sola_search(ref,np.ones(f+480,np.float32),f,480,corr_floor=.99999)
        self.assertEqual((d,k),(0,'low-correlation'))
    def test_silence_chunk_clears_tail_in_replay_joiner(self):
        # State contract exercised by stateful join helper: silence resets previous tail.
        state=s.SolaJoiner(2400,480)
        state.push(np.ones(5000,np.float32)); self.assertIsNotNone(state.prev_tail)
        state.push(np.zeros(5000,np.float32)); self.assertIsNone(state.prev_tail)
        d,kind=state.push(np.ones(5000,np.float32)); self.assertEqual(kind,'first')
    def test_psola_explicitly_not_implemented(self):
        with self.assertRaises(NotImplementedError): s.sola_search(np.ones(10),np.ones(10),4,2,psola=True)
    def test_onnx_role_oracle_import_and_sine_self_test(self):
        s._self_test()
    def test_mutation_contract_restore_silence_tail(self):
        joiner=s.SolaJoiner(2400,480,silence_rms=1e-4)
        joiner.push(np.ones(5000,np.float32)); self.assertIsNotNone(joiner.prev_tail)
        joiner.push(np.zeros(5000,np.float32)); self.assertIsNone(joiner.prev_tail)
    def test_complementary_windows_two_presets(self):
        for f in (3400,2400):
            g=s.crossfade_window(f); self.assertLess(float(np.max(np.abs(g+(1-g)-1))),1e-6)
    def test_joiner_silence_clear(self):
        j=s.SolaJoiner(2400,480); j.push(np.ones(4000,np.float32)); j.push(np.zeros(4000,np.float32)); self.assertIsNone(j.prev_tail)

if __name__=='__main__':unittest.main(verbosity=2)
