package com.fongmi.android.tv.ui.activity;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentPagerAdapter;
import androidx.leanback.widget.OnChildViewHolderSelectedListener;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;
import androidx.viewpager.widget.ViewPager;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Collect;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.databinding.ActivityCollectBinding;
import com.fongmi.android.tv.model.SiteViewModel;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.ui.adapter.CollectSiteAdapter;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.ui.fragment.CollectFragment;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.SearchSites;
import com.google.gson.reflect.TypeToken;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * TV 搜索结果页（竖排）：左边是站点列表（VerticalGridView），右边是该站点的搜索结果（ViewPager）。
 * 遥控器上下选站点、右键进结果网格；结果网格里按返回回到站点列。
 */
public class CollectActivity extends BaseActivity {

    private ActivityCollectBinding mBinding;
    private CollectSiteAdapter mAdapter;
    private SiteViewModel mViewModel;
    private List<Site> mSites;
    private View mOldView;

    public static void start(Activity activity, String keyword) {
        Intent intent = new Intent(activity, CollectActivity.class);
        intent.putExtra("keyword", keyword);
        activity.startActivity(intent);
    }

    /** 2.4.0：待合并的站点结果（flush 时一次性 add + notify）。 */
    private final List<Result> mPendingResults = new ArrayList<>();
    /** 2.5.1（TASK-08）：本轮搜索里有结果的站点 key（空结果/失败/超时的站会被隐藏页签）。 */
    private final Set<String> mHasResultKeys = new HashSet<>();
    private Runnable mHiddenRefresh;

    /**
     * 2.3.2 起把多个站点结果合并成一次 notifyDataSetChanged（ViewPager 全量通知 + FragmentPagerAdapter 逐页 attach 很贵）。
     * 2.4.0 修正：2.3.2 只把 notify 延后 16ms、mAdapter.add 却立刻执行 —— 这个窗口里 ViewPager 一做 layout 就会校验
     * 条目数（Expected adapter item count: 10, found: 11）抛 IllegalStateException（搜索崩溃）。
     * 现在 add 也跟着排队，由本 Runnable 一次性 add + notifyDataSetChanged。
     */
    private final Runnable mPagerNotify = () -> {
        if (mBinding == null || mBinding.pager.getAdapter() == null || mAdapter == null || mPendingResults.isEmpty()) return;
        List<Result> results = new ArrayList<>(mPendingResults);
        mPendingResults.clear();
        for (Result result : results) {
            try {
                List<Vod> items = result == null ? null : result.getList();
                if (items == null || items.isEmpty()) continue;
                // 2.4.6：结果先写进对应站点页的 Collect 列表（页面还没建好时 initView 会按列表渲染），
                // 页面已经建好（isReady）就顺手 addVideo。站点页在 search() 里已按 SearchSites 顺序（PY 前、点播源后）建好。
                fillPage(0, items);
                int index = indexOfSite(keyOf(items));
                if (index > 0) fillPage(index, items);
            } catch (Exception e) {
                // 2.4.7：单个站点的结果有问题不能把整个搜索页带崩（历史上搜索页已因 NPE / 计数校验崩过多次）
                e.printStackTrace();
            }
        }
    };

    /** 2.4.7：从结果列表第 1 条取站点 key；Vod.getSite() 可空，这里全程判空。 */
    private static String keyOf(List<Vod> items) {
        if (items == null || items.isEmpty()) return null;
        Vod vod = items.get(0);
        Site site = vod == null ? null : vod.getSite();
        return site == null ? null : site.getKey();
    }

    /** 2.4.6：把一批结果填进第 index 页（0=全部）：先入 Collect 列表，页面就绪再补 addVideo。 */
    private void fillPage(int index, List<Vod> items) {
        if (mAdapter == null || index < 0 || index >= mAdapter.getRealCount()) return;
        Collect collect = mAdapter.get(index);
        if (collect == null) return;
        collect.getList().addAll(items);
        // 2.5.1：记下「这站有结果」，搜索收尾时没结果的站（空/失败/超时）页签会隐藏
        if (index > 0 && items != null && !items.isEmpty()) mHasResultKeys.add(collect.getSite().getKey());
        CollectFragment page = fragmentAt(index);
        if (page != null && page.isReady()) page.addVideo(items);
    }

    /** 2.4.6：站点在站点列里的位置（1 起，0 是「全部」）；找不到返回 -1。 */
    private int indexOfSite(String key) {
        if (mAdapter == null || key == null) return -1;
        for (int i = 1; i < mAdapter.getRealCount(); i++) {
            Collect collect = mAdapter.get(i);
            String k = collect == null ? null : collect.getSite().getKey();
            if (android.text.TextUtils.equals(k, key)) return i;
        }
        return -1;
    }

    /** 2.4.6：该页的结果 fragment 若已实例化就拿它补结果；还没创建的话等创建时 Collect 里的列表已经是新的。 */
    private CollectFragment fragmentAt(int index) {
        if (mBinding == null || mBinding.pager == null) return null;
        Fragment fragment = getSupportFragmentManager().findFragmentByTag("android:switcher:" + mBinding.pager.getId() + ":" + index);
        return fragment instanceof CollectFragment ? (CollectFragment) fragment : null;
    }

    private String getKeyword() {
        return getIntent().getStringExtra("keyword");
    }

    @Override
    protected ViewBinding getBinding() {
        return mBinding = ActivityCollectBinding.inflate(getLayoutInflater());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        getIntent().putExtras(intent);
        App.removeCallbacks(mPagerNotify);
        App.removeCallbacks(mHiddenRefresh);
        mPendingResults.clear();
        mHasResultKeys.clear();
        mAdapter.clear();
        setPager();
        search();
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        setRecyclerView();
        setViewModel();
        saveKeyword();
        setSites();
        setPager();
        search();
    }

    private boolean syncing;

    @Override
    protected void initEvent() {
        mBinding.pager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
            @Override
            public void onPageSelected(int position) {
                if (syncing) return;
                syncing = true;
                mAdapter.setSelected(position);
                // 2.5.1：站点列可能隐藏了空站点 —— 页位置（真实）换回可见行位置
                mBinding.collectSites.setSelectedPosition(Math.max(0, mAdapter.toVisible(position)));
                syncing = false;
            }
        });
        mBinding.collectSites.addOnChildViewHolderSelectedListener(new OnChildViewHolderSelectedListener() {
            @Override
            public void onChildViewHolderSelected(@NonNull RecyclerView parent, @Nullable RecyclerView.ViewHolder child, int position, int subposition) {
                try {
                    onChildSelected(child);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        });
    }

    private void setRecyclerView() {
        mBinding.collectSites.setVerticalSpacing(ResUtil.dp2px(8));
        mBinding.collectSites.setAdapter(mAdapter = new CollectSiteAdapter());
    }

    private void setViewModel() {
        mViewModel = new ViewModelProvider(this).get(SiteViewModel.class);
        mViewModel.getSearch().observe(this, result -> {
            if (result == null || result.getList().isEmpty()) return;
            // 2.4.0：结果先排队，由 mPagerNotify 合并成一批处理（站点页预建好了，不用再 notify）
            mPendingResults.add(result);
            App.post(mPagerNotify, 16);
        });
        // 2.5.1（TASK-08）：站点一个个完成后，150ms 合并一次把「空结果/失败/超时」的页签隐藏（App.post 自带 removeCallbacks）
        mViewModel.getFinishedSites().observe(this, finished -> {
            mHiddenRefresh = this::applyHidden;
            App.post(mHiddenRefresh, 150);
        });
    }

    /** 2.5.1：按「已结束的站 - 有结果的站」算出要隐藏的页签并交给站点列（真实页全保留，只过滤显示）。 */
    private void applyHidden() {
        if (mAdapter == null || mViewModel == null) return;
        Set<String> finished = mViewModel.getFinishedSites().getValue();
        if (finished == null) return;
        Set<String> hidden = new HashSet<>();
        for (int i = 1; i < mAdapter.getRealCount(); i++) {
            String key = mAdapter.get(i).getSite().getKey();
            if (finished.contains(key) && !mHasResultKeys.contains(key)) hidden.add(key);
        }
        mAdapter.setHidden(hidden);
        int selected = mAdapter.getSelectedIndex();
        if (selected > 0 && hidden.contains(mAdapter.get(selected).getSite().getKey())) {
            mAdapter.setSelected(0);
            mBinding.pager.setCurrentItem(0);
            mBinding.collectSites.setSelectedPosition(0);
        }
    }

    @Override
    protected void onDestroy() {
        App.removeCallbacks(mHiddenRefresh);
        App.removeCallbacks(mPagerNotify);
        super.onDestroy();
    }

    private void saveKeyword() {
        List<String> items = Setting.getKeyword().isEmpty() ? new ArrayList<>() : App.gson().fromJson(Setting.getKeyword(), TypeToken.getParameterized(List.class, String.class).getType());
        items.remove(getKeyword());
        items.add(0, getKeyword());
        if (items.size() > 9) items.remove(9);
        Setting.putKeyword(App.gson().toJson(items));
    }

    private void setSites() {
        // PY 接口站点排到最后（其它站点保持配置顺序）
        mSites = SearchSites.searchable();
    }

    private void setPager() {
        mBinding.pager.setOffscreenPageLimit(1);
        mBinding.pager.setAdapter(new PageAdapter(getSupportFragmentManager()));
    }

    private void search() {
        if (mSites.isEmpty()) return;
        // 2.4.6：站点列一开始就按 SearchSites 顺序（PY 在前、点播源在后）把全部站点页建好，结果到了往各自页里填 ——
        // 以前是「结果到了才追加」，顺序=到达顺序（并发搜索谁先回谁在前），PY 源常被后来的点播源挤到后面。
        if (mAdapter == null || mBinding.pager.getAdapter() == null) return;
        mHasResultKeys.clear();
        mAdapter.clear();
        mAdapter.add(Collect.all());
        for (Site site : mSites) mAdapter.add(new Collect(site, new ArrayList<>()));
        mBinding.pager.getAdapter().notifyDataSetChanged();
        mBinding.result.setText(getString(R.string.collect_result, getKeyword()));
        mViewModel.searchContent(mSites, getKeyword(), false);
    }

    private void onChildSelected(@Nullable RecyclerView.ViewHolder child) {
        if (mOldView != null) mOldView.setSelected(false);
        if ((mOldView = child != null ? child.itemView : null) == null) return;
        mOldView.setSelected(true);
        App.post(mRunnable, 100);
    }

    private final Runnable mRunnable = new Runnable() {
        @Override
        public void run() {
            if (mBinding == null || mAdapter == null) return;
            // 站点列里拿到的是可见行位置 → 换成真实页位置（空站点页签被隐藏后两者不同）
            int position = mBinding.collectSites.getSelectedPosition();
            if (position < 0 || position >= mAdapter.getVisibleCount()) return;
            int real = mAdapter.toReal(position);
            if (real < 0 || real >= mAdapter.getRealCount() || mBinding.pager.getCurrentItem() == real) return;
            syncing = true;
            mBinding.pager.setCurrentItem(real);
            syncing = false;
        }
    };

    /** 结果网格按左键（最左列）时把焦点挪回站点列。 */
    public boolean focusSites() {
        if (mBinding == null || mBinding.collectSites.getAdapter() == null || mAdapter.getRealCount() == 0) return false;
        // 2.4.1：站点列如果还没有选中项（没装过焦点），先按当前页设一下，requestFocus 才会落到正确那条上
        // 2.5.1：站点列里是可见行下标（隐藏了空站点页签）
        if (mBinding.collectSites.getSelectedPosition() < 0) {
            int real = Math.max(0, Math.min(mBinding.pager.getCurrentItem(), mAdapter.getRealCount() - 1));
            mBinding.collectSites.setSelectedPosition(Math.max(0, mAdapter.toVisible(real)));
        }
        return mBinding.collectSites.requestFocus();
    }

    @Override
    protected void onBackInvoked() {
        mViewModel.stopSearch();
        super.onBackInvoked();
    }

    /**
     * 2.1.2：改继承 FragmentPagerAdapter（原先 FragmentStatePagerAdapter）——
     * 每来一个站点结果就 notifyDataSetChanged，前者会把已有页面 fragment 全部销毁重建
     * （重建时 initView 又 addVideo 整页结果），N 个站点就有 O(N^2) 的卡片创建 → TV 上搜索结果页卡死。
     * FragmentPagerAdapter 用 attach/detach 保住已有 fragment，只有新增位置才会新建。
     */
    class PageAdapter extends FragmentPagerAdapter {

        public PageAdapter(@NonNull FragmentManager fm) {
            super(fm, BEHAVIOR_SET_USER_VISIBLE_HINT);
        }

        @NonNull
        @Override
        public Fragment getItem(int position) {
            return CollectFragment.newInstance(getKeyword(), mAdapter.get(position));
        }

        @Override
        public int getCount() {
            return mAdapter.getRealCount();
        }

    }
}
