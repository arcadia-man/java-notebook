#include <iostream>
#include <vector>
#include <set>
#include <string>

using namespace std;

void twosum()
{
    int target = 100;
    vector<int> numbers = {94, 6, 5, 95};
    set<vector<int>> ans;
    unordered_map<int, bool> mp;

    for (auto i : numbers)
    {
        mp[i] = true;
    }

    for (auto i : numbers)
    {
        if (mp[target - i])
        {
            vector<int> temp = {i, target - i};
            sort(temp.begin(), temp.end());
            ans.insert(temp);
        }
    }

    for (auto i : ans)
    {
        cout << i[0] << ' ' << i[1] << endl;
    }
};

void longestNonRepeatingSubstring()
{
    string s = "pritammast";
    int left = 0, right = 0, maxLen = 0;
    unordered_map<char, int> mp;
    while (right < s.size())
    {
        if (mp[s[right]])
        {
            maxLen = max(maxLen, right - left);
            left++;
            mp[s[left]]--;
        }
        else
        {
            mp[s[right]]++;
            right++;
        }
    }
    cout << maxLen << endl;
};

bool solveWordBreak(string &s, int start, unordered_map<string, bool> &dict, vector<int> &dp)
{
    if (start == s.size())
        return true;
    if (dp[start] != -1)
        return dp[start];

    for (int end = start + 1; end <= s.size(); end++)
    {
        string prefix = s.substr(start, end - start);
        if (dict[prefix] && solveWordBreak(s, end, dict, dp))
        {
            return dp[start] = true;
        }
    }
    return dp[start] = false;
}

void wordBreak()
{
    string s = "leetcode";
    vector<string> wordDict = {"leet", "code"};
    unordered_map<string, bool> dict;
    for (auto &word : wordDict)
        dict[word] = true;
    vector<int> dp(s.size(), -1);
    cout << solveWordBreak(s, 0, dict, dp);
}

int main()
{
    twosum();
    longestNonRepeatingSubstring();
    wordBreak();
    return 0;
}